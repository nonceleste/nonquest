package com.nonquest.app.queue

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Sleeps by wall-clock [SystemClock.elapsedRealtime] and schedules an [AlarmManager] wake-up so OEMs
 * that proxy-release long-held wake locks cannot freeze the queue when the screen turns off.
 */
class WakeSleeper(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val wakeLock by lazy {
        context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nonquest:tick")
            .apply { setReferenceCounted(false) }
    }
    private val nextToken = AtomicInteger(1)
    private val waiting = ConcurrentHashMap<Int, () -> Unit>()
    private val action = "${context.packageName}.WAKE_TICK"
    @Volatile private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action != action) return
            val token = intent.getIntExtra(EXTRA_TOKEN, 0)
            if (token == 0) return
            val wake = waiting.remove(token) ?: return
            runCatching { wakeLock.acquire(WAKE_HOLD_MS) }
            wake()
        }
    }

    private fun ensureRegistered() {
        if (registered) return
        synchronized(this) {
            if (registered) return
            ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
            registered = true
        }
    }

    suspend fun sleep(millis: Long) {
        if (millis <= 0L) return
        ensureRegistered()
        awaitDeadline(millis, SystemClock::elapsedRealtime, ::delay) { deadline, onWake ->
            val token = nextToken.getAndIncrement()
            waiting[token] = onWake
            val intent = PendingIntent.getBroadcast(
                context,
                token,
                Intent(action).setPackage(context.packageName).putExtra(EXTRA_TOKEN, token),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (!scheduleAlarm(deadline, intent)) {
                waiting.remove(token)
                intent.cancel()
                return@awaitDeadline {}
            }
            return@awaitDeadline {
                waiting.remove(token)
                runCatching { alarms.cancel(intent) }
                intent.cancel()
            }
        }
    }

    private fun scheduleAlarm(deadline: Long, intent: PendingIntent): Boolean {
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exact) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, intent)
                return true
            } catch (_: SecurityException) {
            } catch (_: IllegalStateException) {
                return false
            }
        }
        return runCatching { alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, intent) }.isSuccess
    }

    private companion object {
        const val EXTRA_TOKEN = "token"
        const val WAKE_HOLD_MS = 30_000L
    }
}

/**
 * Races an in-process timer against an external wake-up callback and enforces that at least [millis]
 * of real elapsed time have passed before returning so Discord never receives early progress ticks.
 */
internal suspend fun awaitDeadline(
    millis: Long,
    now: () -> Long,
    wait: suspend (Long) -> Unit,
    scheduleWake: (deadline: Long, onWake: () -> Unit) -> () -> Unit
) {
    if (millis <= 0L) return
    val deadline = now() + millis
    val woken = CompletableDeferred<Unit>()
    val cancelAlarm = scheduleWake(deadline) { woken.complete(Unit) }
    try {
        coroutineScope {
            val timer = launch {
                wait(millis)
                woken.complete(Unit)
            }
            woken.await()
            timer.cancel()
        }
        while (true) {
            val left = deadline - now()
            if (left <= 0L) break
            wait(left)
        }
    } finally {
        cancelAlarm()
    }
}
