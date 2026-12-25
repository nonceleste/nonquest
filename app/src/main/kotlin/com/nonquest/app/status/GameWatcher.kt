package com.nonquest.app.status

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Sees which game is open. Android tells this only after the user allowed usage access. */
class GameWatcher(private val context: Context, private val library: GameLibrary) {
    private val usage = context.getSystemService(UsageStatsManager::class.java)
    private var play: Play? = null
    private var readUntil = 0L

    private val _allowed = MutableStateFlow(readAccess())
    val allowed: StateFlow<Boolean> = _allowed.asStateFlow()

    fun refreshAccess() {
        _allowed.value = readAccess()
    }

    @Suppress("DEPRECATION")
    private fun readAccess(): Boolean =
        context.getSystemService(AppOpsManager::class.java).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED

    fun askAccess() {
        listOf(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}")),
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        ).any { open(it) }
    }

    private fun open(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    suspend fun current(now: Long): Pair<PhoneGame, Play>? = withContext(Dispatchers.Default) {
        val names = mutableMapOf<String, PhoneGame?>()
        fun game(name: String) = names.getOrPut(name) { library.gameOf(name) }
        for (event in newEvents(now)) play = play.after(event) { game(it) != null }
        play?.takeIf { it.isOn(now) }?.let { on -> game(on.packageName)?.let { it to on } }
    }

    private fun newEvents(now: Long): List<AppEvent> {
        val events = usage.queryEvents(maxOf(readUntil + 1, now - LOOK_BACK_MS), now) ?: return emptyList()
        val found = mutableListOf<AppEvent>()
        val event = UsageEvents.Event()
        while (events.getNextEvent(event)) {
            readUntil = maxOf(readUntil, event.timeStamp)
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) found += AppEvent(event.timeStamp, event.packageName)
            if (event.eventType == SCREEN_OFF) found += AppEvent(event.timeStamp, null)
        }
        return found
    }

    private companion object {
        const val LOOK_BACK_MS = 6 * 60 * 60 * 1000L

        /** UsageEvents.Event.SCREEN_NON_INTERACTIVE, which older Android versions never send. */
        const val SCREEN_OFF = 16
    }
}
