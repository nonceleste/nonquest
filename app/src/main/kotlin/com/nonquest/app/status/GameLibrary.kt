package com.nonquest.app.status

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** A game on this phone. The [store] page has its exact name and picture. [known] helps out when there is no page. */
data class PhoneGame(val packageName: String, val label: String, val known: Game?, val store: StoreGame? = null) {
    val name: String get() = store?.name ?: label
    val image: String get() = store?.image ?: known?.image.orEmpty()
}

/** Discord's public list of games, kept on the phone for a week, and the games installed here. The list of installed games never leaves the phone. */
class GameLibrary(context: Context, private val scope: CoroutineScope) {
    private val packages = context.packageManager
    private val file = File(context.filesDir, "games-2.json")
    private val json = Json { ignoreUnknownKeys = true }
    private var job: Job? = null

    init {
        File(context.filesDir, "games.json").delete()
    }

    /** Null until the list was read once. */
    private val _games = MutableStateFlow<List<Game>?>(null)
    val games: StateFlow<List<Game>?> = _games.asStateFlow()

    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed.asStateFlow()

    private var byPackage = emptyMap<String, Game>()
    private val stored = context.getSharedPreferences("games", Context.MODE_PRIVATE)
    private val missedAt = ConcurrentHashMap<String, Long>()

    /** Adds what the game's page on Google Play says. It is kept, so each game is looked up once. */
    suspend fun described(game: PhoneGame): PhoneGame = withContext(Dispatchers.IO) {
        val saved = stored.getString(game.packageName, null)?.let { runCatching { json.decodeFromString<StoreGame>(it) }.getOrNull() }
        if (saved != null) return@withContext game.copy(store = saved)
        val now = System.currentTimeMillis()
        if (now - (missedAt[game.packageName] ?: 0) < RETRY_MS) return@withContext game
        val found = playPage(game.packageName)?.let(Web::read)?.let(::readPlayPage)
        if (found == null) missedAt[game.packageName] = now else stored.edit { putString(game.packageName, json.encodeToString(found)) }
        game.copy(store = found)
    }

    /** The logo of a game from the list. Where Discord has only a cut poster, the page of the same game in a store has the complete picture. */
    suspend fun artOf(game: Game): String = withContext(Dispatchers.IO) {
        if (game.hasLogo || game.packages.isEmpty() && game.xbox.isEmpty()) return@withContext game.image
        val key = "art-${game.id}"
        stored.getString(key, null)?.let { return@withContext it }
        val now = System.currentTimeMillis()
        if (now - (missedAt[key] ?: 0) < RETRY_MS) return@withContext game.image
        val pages = { game.packages.take(3).mapNotNull(::playPage).mapNotNull(Web::read).mapNotNull(::readPlayPage) }
        val found = bestPage(game.name, pages()) ?: bestPage(game.name, xboxPage(game.xbox)?.let(Web::read)?.let(::readXbox).orEmpty())
        if (found == null) missedAt[key] = now else stored.edit { putString(key, found.image) }
        found?.image ?: game.image
    }

    /** Discord's list knows computer games best, and the App Store knows the ones for phones. */
    suspend fun fromStore(query: String): List<Game> = withContext(Dispatchers.IO) {
        Web.read(appStoreSearch(query, Locale.getDefault().country))?.let { readAppStore(it, query) }.orEmpty()
    }

    fun load() {
        if (job?.isActive == true || _games.value != null && isFresh()) return
        job = scope.launch {
            _failed.value = false
            if (_games.value == null) withContext(Dispatchers.IO) { saved() }?.let(::use)
            if (_games.value == null || !isFresh()) withContext(Dispatchers.IO) { download() }?.let(::use)
            _failed.value = _games.value == null
        }
    }

    private fun use(list: List<Game>) {
        byPackage = list.flatMap { game -> game.packages.map { it to game } }.toMap()
        _games.value = list
    }

    private fun isFresh() = System.currentTimeMillis() - file.lastModified() < TimeUnit.DAYS.toMillis(7)

    private fun saved(): List<Game>? = if (!file.exists()) null else try {
        json.decodeFromString<List<Game>>(file.readText())
    } catch (_: SerializationException) {
        null
    }

    private fun download(): List<Game>? {
        val connection = URL(LIST_URL).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            if (connection.responseCode != 200) return null
            val list = connection.inputStream.use(::readGames).ifEmpty { return null }
            val fresh = File(file.path + ".tmp")
            fresh.writeText(json.encodeToString(list))
            if (!fresh.renameTo(file)) fresh.delete()
            list
        } catch (_: IOException) {
            null
        } catch (_: SerializationException) {
            null
        } finally {
            connection.disconnect()
        }
    }

    suspend fun installed(): List<PhoneGame> = withContext(Dispatchers.Default) {
        packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.distinct().mapNotNull(::gameOf).sortedBy { it.name.lowercase() }
    }

    /** Null when this app is not a game. */
    fun gameOf(packageName: String): PhoneGame? = try {
        val app = packages.getApplicationInfo(packageName, 0)
        val known = byPackage[packageName]
        if (known == null && !isGame(app)) null else PhoneGame(packageName, packages.getApplicationLabel(app).toString(), known)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    // Older games set only the flag.
    @Suppress("DEPRECATION")
    private fun isGame(app: ApplicationInfo) = app.category == ApplicationInfo.CATEGORY_GAME || app.flags and ApplicationInfo.FLAG_IS_GAME != 0

    private companion object {
        const val LIST_URL = "https://discord.com/api/v9/applications/detectable"
        const val RETRY_MS = 10 * 60 * 1000L
    }
}
