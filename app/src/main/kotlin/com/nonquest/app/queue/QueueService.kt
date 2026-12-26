package com.nonquest.app.queue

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
import com.nonquest.app.i18n.tr
import com.nonquest.app.notice.Channel
import com.nonquest.app.notice.Destination
import com.nonquest.app.notice.Notices
import com.nonquest.app.quests.durationLabel
import com.nonquest.app.quests.finishedLabel
import com.nonquest.app.quests.subtitle
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Static remaining time so an OEM-frozen notification never ticks past zero into negative time. */
internal fun countdownHeadline(left: Double): String =
    if (!left.isFinite() || left <= 0.0) tr("Almost done")
    else tr("%s left", durationLabel(left)).replaceFirstChar { it.uppercase() }

/** Keeps the app alive with the screen off while a queue runs, and shows its progress. */
class QueueService : Service() {
    private val scope = MainScope()
    private var lastStartId = 0
    private var finished = false
    private val app get() = application as NonquestApp
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nonquest:queue").apply { setReferenceCounted(false) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        app.notices.createChannels()
        // Stopping before this call crashes the app, and a queue can end before onStartCommand runs.
        showForeground()
        app.notices.cancel(Notices.QUEUE_ID)
        scope.launch {
            combine(app.queue.state, app.session.state) { queue, _ -> queue }.collect { queue ->
                if (queue.phase == QueuePhase.RUNNING) {
                    finished = false
                    app.notices.show(Notices.PROGRESS_ID, progress(queue))
                } else {
                    finish(queue)
                }
            }
        }
        scope.launch {
            while (isActive) {
                if (app.queue.state.value.phase == QueuePhase.RUNNING) wakeLock.acquire(2 * AWAKE_STEP_MS)
                delay(AWAKE_STEP_MS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        showForeground()
        if (intent?.action == ACTION_PAUSE) app.queue.pause()
        if (app.queue.state.value.phase == QueuePhase.RUNNING) {
            finished = false
            wakeLock.acquire(MAX_AWAKE_MS)
        } else {
            finish(app.queue.state.value)
        }
        return START_NOT_STICKY
    }

    private fun showForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, Notices.PROGRESS_ID, progress(app.queue.state.value), type)
    }

    // Android 15 ends this kind of service after six hours a day.
    override fun onTimeout(startId: Int, fgsType: Int) = app.queue.pause("Android stopped the queue after six hours. Resume it when you are ready.")

    // Swiping the app away closes the window that keeps Discord's page running.
    override fun onTaskRemoved(rootIntent: Intent?) = app.queue.pause("The queue paused because the app was closed.")

    override fun onDestroy() {
        if (wakeLock.isHeld) wakeLock.release()
        scope.cancel()
        super.onDestroy()
    }

    private fun finish(queue: QueueState) {
        if (!finished) {
            finished = true
            val notice = queue.notice
            when {
                queue.phase == QueuePhase.PAUSED && notice != null -> app.notices.news(Notices.QUEUE_ID, Channel.QUEUE, Destination.QUEUE, tr("The queue is paused"), tr(notice))
                queue.phase == QueuePhase.IDLE && queue.done + queue.failed > 0 -> app.notices.news(
                    Notices.REWARDS_ID, Channel.QUEUE, Destination.REWARDS,
                    if (queue.done > 0) finishedLabel(queue.done) else tr("%s did not finish", queue.failed),
                    when {
                        queue.done == 0 -> tr("Tap to see why")
                        queue.failed > 0 -> tr("%s did not finish. Tap to see why.", queue.failed)
                        else -> tr("Tap to claim your rewards")
                    },
                    if (queue.done > 0) R.color.notif_done else R.color.notif_failed
                )
            }
        }
        if (wakeLock.isHeld) wakeLock.release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (lastStartId > 0) stopSelf(lastStartId) else stopSelf()
    }

    private fun progress(queue: QueueState): Notification {
        val item = queue.running
        val quest = app.session.state.value.quests.find { it.id == item?.id }
        val builder = app.notices.builder(Channel.PROGRESS, Destination.QUEUE).setOngoing(true).setSilent(true).setOnlyAlertOnce(true).setShowWhen(false)
            .addAction(0, tr("Pause"), action(ACTION_PAUSE))
        val state = app.session.state.value
        if (queue.isJoining(state.quests, state.enrollBlockedUntil > System.currentTimeMillis())) {
            val (joined, total) = queue.joined(state.quests)
            return app.notices.card(builder, tr("Joining quests"), tr("%s of %s joined", joined, total), R.color.notif_timer_calm)
        }
        if (quest == null || item == null) {
            return app.notices.card(builder, tr("Starting the queue"), "nonquest", R.color.notif_timer_calm)
        }
        val value = maxOf(item.value, quest.progress)
        val left = quest.timeLeft(item.speed, item.value)
        val percent = tr("%s% complete", if (quest.target > 0) (value / quest.target * 100).toInt().coerceIn(0, 100) else 0)
        return app.notices.card(builder, countdownHeadline(left), percent, R.color.notif_timer_calm, quest.subtitle())
    }

    private fun action(name: String): PendingIntent =
        PendingIntent.getForegroundService(this, name.hashCode(), Intent(this, QueueService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)

    companion object {
        private const val ACTION_PAUSE = "pause"
        private const val MAX_AWAKE_MS = 6 * 60 * 60 * 1000L
        private const val AWAKE_STEP_MS = 10 * 60 * 1000L

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, QueueService::class.java)) }
        }
    }
}
