package com.nonquest.app.status

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nonquest.app.NonquestApp
import com.nonquest.app.R
import com.nonquest.app.discord.DiscordStatus
import com.nonquest.app.i18n.tr
import com.nonquest.app.notice.Channel
import com.nonquest.app.notice.Destination
import com.nonquest.app.notice.Notices
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Keeps Discord's page connected while a status shows. It has its own type, because Android limits the queue's type to six hours a day. */
class StatusService : Service() {
    private val scope = MainScope()
    private val app get() = application as NonquestApp
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nonquest:status").apply { setReferenceCounted(false) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        app.notices.createChannels()
        showForeground()
        scope.launch {
            combine(app.status.running, app.status.wanted, ::Pair).collect { (running, status) ->
                if (!running) finish() else app.notices.show(Notices.STATUS_ID, notice(status))
            }
        }
        scope.launch {
            while (isActive) {
                wakeLock.acquire(2 * AWAKE_STEP_MS)
                delay(AWAKE_STEP_MS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        showForeground()
        if (intent?.action == ACTION_OFF) app.status.turnOff()
        return START_NOT_STICKY
    }

    private fun showForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, Notices.STATUS_ID, notice(app.status.wanted.value), type)
    }

    // Swiping the app away closes the window that keeps Discord's page running.
    override fun onTaskRemoved(rootIntent: Intent?) = app.status.windowClosed()

    override fun onDestroy() {
        if (wakeLock.isHeld) wakeLock.release()
        scope.cancel()
        super.onDestroy()
    }

    private fun finish() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        scope.cancel()
    }

    private fun notice(status: DiscordStatus?): Notification {
        val off = PendingIntent.getForegroundService(this, ACTION_OFF.hashCode(), Intent(this, StatusService::class.java).setAction(ACTION_OFF), PendingIntent.FLAG_IMMUTABLE)
        // A group of its own, so Android does not stack it with the queue.
        val builder = app.notices.builder(Channel.STATUS, Destination.HOME).setOngoing(true).setSilent(true).setOnlyAlertOnce(true).setShowWhen(false).setGroup("status")
            .addAction(0, tr("Turn off"), off)
        return app.notices.card(builder, tr("Discord status is on"), status?.line() ?: tr("Waiting for a game or music"), R.color.notif_timer_calm)
    }

    private fun DiscordStatus.line(): String = if (type == StatusKind.LISTENING.code && details.isNotBlank()) listOf(details, state).filter { it.isNotBlank() }.joinToString(", ") else name

    companion object {
        private const val ACTION_OFF = "off"
        private const val AWAKE_STEP_MS = 10 * 60 * 1000L

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, StatusService::class.java)) }
        }
    }
}
