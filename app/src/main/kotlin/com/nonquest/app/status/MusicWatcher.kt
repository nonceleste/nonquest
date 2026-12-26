package com.nonquest.app.status

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.media.MediaBrowserService
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * Android gives the players only to apps with notification access, and that access is all this service is for.
 * The manifest turns every kind of notification off for it from Android 12 on. It also lets go at once, so older versions send it nothing either.
 */
class MusicAccess : NotificationListenerService() {
    override fun onListenerConnected() = requestUnbind()
}

/** An app that can play something. [known] says that it calls itself a music app. */
data class MusicApp(val packageName: String, val label: String, val known: Boolean, val playing: Boolean)

/** Sees what the players on this phone play. */
class MusicWatcher(private val context: Context) {
    private val packages = context.packageManager
    private val sessions = context.getSystemService(MediaSessionManager::class.java)
    private val access = ComponentName(context, MusicAccess::class.java)
    @Volatile private var musicApps: Set<String>? = null

    /** Songs are not written down. The covers of this session are kept so each song is looked up once. */
    private val covers = object : LinkedHashMap<Triple<String, String, String>, String>() {
        override fun removeEldestEntry(eldest: Map.Entry<Triple<String, String, String>, String>) = size > MAX_COVERS
    }

    private val _allowed = MutableStateFlow(readAccess())
    val allowed: StateFlow<Boolean> = _allowed.asStateFlow()

    fun refreshAccess() {
        _allowed.value = readAccess()
    }

    private fun readAccess(): Boolean = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    fun askAccess() {
        val details = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) null
        else Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, access.flattenToString())
        listOfNotNull(details, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)).any(::open)
    }

    /** From Android 13 on, apps from outside the Play Store must first be freed there. */
    fun openAppInfo() {
        open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }

    private fun open(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    private fun controllers(): List<MediaController> = try {
        sessions.getActiveSessions(access)
    } catch (_: SecurityException) {
        _allowed.value = false
        emptyList()
    }

    /** Emits whenever a media session starts, stops, changes track, or updates playback state. */
    fun changes(): Flow<Unit> = callbackFlow {
        val handler = Handler(Looper.getMainLooper())
        val tracked = mutableMapOf<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()
        fun sync(list: List<MediaController>) {
            val next = list.map { it.sessionToken }.toSet()
            tracked.keys.filter { it !in next }.forEach { token ->
                tracked.remove(token)?.let { (controller, callback) -> runCatching { controller.unregisterCallback(callback) } }
            }
            list.forEach { controller ->
                val token = controller.sessionToken
                if (token in tracked) return@forEach
                val callback = object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) { trySend(Unit) }
                    override fun onMetadataChanged(metadata: MediaMetadata?) { trySend(Unit) }
                    override fun onSessionDestroyed() {
                        tracked.remove(token)?.let { (c, cb) -> runCatching { c.unregisterCallback(cb) } }
                        trySend(Unit)
                    }
                }
                if (runCatching { controller.registerCallback(callback, handler) }.isSuccess) tracked[token] = controller to callback
            }
        }
        val listener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
            sync(list.orEmpty())
            trySend(Unit)
        }
        val registered = try {
            sessions.addOnActiveSessionsChangedListener(listener, access, handler)
            sync(controllers())
            true
        } catch (_: SecurityException) {
            _allowed.value = false
            false
        }
        awaitClose {
            if (registered) runCatching { sessions.removeOnActiveSessionsChangedListener(listener) }
            tracked.values.forEach { (controller, callback) -> runCatching { controller.unregisterCallback(callback) } }
            tracked.clear()
        }
    }.flowOn(Dispatchers.Main.immediate)

    suspend fun current(settings: StatusSettings, now: Long): Song? = withContext(Dispatchers.Default) {
        val known = musicApps ?: readMusicApps().also { musicApps = it }
        controllers().filter { settings.follows(it.packageName, it.packageName in known) }.firstNotNullOfOrNull { it.song(now) }
    }

    private fun MediaController.song(now: Long): Song? {
        val state = playbackState?.takeIf { it.state == PlaybackState.STATE_PLAYING } ?: return null
        val data = metadata ?: return null
        val title = data.text(MediaMetadata.METADATA_KEY_TITLE) ?: data.text(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return null
        val artist = data.text(MediaMetadata.METADATA_KEY_ARTIST) ?: data.text(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: data.text(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        val report = Report(state.position.coerceAtLeast(0), state.lastPositionUpdateTime)
        val age = if (report.at > 0) (SystemClock.elapsedRealtime() - report.at).coerceAtLeast(0) else 0
        return Song(packageName, labelOf(packageName), title, artist.orEmpty(), data.text(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(), data.getLong(MediaMetadata.METADATA_KEY_DURATION), report = report)
            .playedAt(state.playbackSpeed, age, now)
    }

    private fun MediaMetadata.text(key: String): String? = getString(key)?.trim()?.takeIf { it.isNotEmpty() }

    /** The music apps on this phone, and other apps that play something right now. */
    suspend fun apps(): List<MusicApp> = withContext(Dispatchers.Default) {
        val known = readMusicApps()
        musicApps = known
        val active = controllers().associate { it.packageName to (it.playbackState?.state == PlaybackState.STATE_PLAYING) }
        (known + active.keys - context.packageName).map { MusicApp(it, labelOf(it), it in known, active[it] == true) }
            .sortedWith(compareBy({ !it.playing }, { !it.known }, { it.label.lowercase() }))
    }

    /** Only apps the user can open. The list never leaves the phone. */
    private fun readMusicApps(): Set<String> {
        val players = packages.queryIntentServices(Intent(MediaBrowserService.SERVICE_INTERFACE), 0).map { it.serviceInfo.packageName }.toSet()
        return packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.applicationInfo }
            .filter { isMusicApp(it.packageName, it.category == ApplicationInfo.CATEGORY_AUDIO, it.packageName in players) }.map { it.packageName }.toSet()
    }

    private fun info(packageName: String): ApplicationInfo? = try {
        packages.getApplicationInfo(packageName, 0)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun labelOf(packageName: String): String = info(packageName)?.let { packages.getApplicationLabel(it).toString() } ?: packageName

    /** Empty when there is no cover. A failed search is tried again with the next song only. */
    suspend fun coverOf(song: Song): String {
        covers[song.track]?.let { return it }
        val address = coverSearch(song) ?: return ""
        val answer = withContext(Dispatchers.IO) { Web.read(address) } ?: return ""
        return readCover(answer, song).also { covers[song.track] = it }
    }

    private companion object {
        const val MAX_COVERS = 50
    }
}
