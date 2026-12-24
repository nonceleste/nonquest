package com.nonquest.app.queue

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nonquest.app.MainActivity
import com.nonquest.app.NonquestApp
import com.nonquest.app.R
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.durationLabel
import com.nonquest.app.quests.title
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Keeps the app alive with the screen off while a queue runs, and shows its progress. */
class QueueService : Service() {
    private val scope = MainScope()
    private val app get() = application as NonquestApp
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nonquest:queue").apply { setReferenceCounted(false) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(PROGRESS, tr("Queue progress"), NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(NotificationChannel(DONE, tr("Queue finished"), NotificationManager.IMPORTANCE_DEFAULT))
        // Stopping before this call crashes the app, and a queue can end before onStartCommand runs.
        showForeground()
        manager.cancel(DONE_ID)
        scope.launch {
            combine(app.queue.state, app.session.state) { queue, _ -> queue }.collect { queue ->
                if (queue.phase == QueuePhase.RUNNING) manager.notify(PROGRESS_ID, progress(queue)) else finish(queue, manager)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        showForeground()
        when (intent?.action) {
            ACTION_PAUSE -> app.queue.pause()
            ACTION_STOP -> app.queue.stop()
            else -> wakeLock.acquire(MAX_AWAKE_MS)
        }
        return START_NOT_STICKY
    }

    private fun showForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, PROGRESS_ID, progress(app.queue.state.value), type)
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

    private fun finish(queue: QueueState, manager: NotificationManager) {
        val notice = queue.notice
        when {
            queue.phase == QueuePhase.PAUSED && notice != null -> manager.notify(DONE_ID, news(tr("The queue is paused"), tr(notice)))
            queue.phase == QueuePhase.IDLE && queue.done + queue.failed > 0 -> manager.notify(
                DONE_ID,
                news(
                    if (queue.done > 0) tr("%s quests finished", queue.done) else tr("%s did not finish", queue.failed),
                    when {
                        queue.done == 0 -> tr("Open nonquest to see why")
                        queue.failed > 0 -> tr("%s did not finish. Open nonquest to see why.", queue.failed)
                        else -> tr("Open nonquest to claim your rewards")
                    }
                )
            )
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        scope.cancel()
    }

    private fun news(title: String, text: String): Notification =
        base(DONE).setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true).build()

    private fun progress(queue: QueueState): Notification {
        val quests = app.session.state.value.quests
        val item = queue.running
        val quest = quests.find { it.id == item?.id }
        val builder = base(PROGRESS).setOngoing(true).setOnlyAlertOnce(true)
            .setContentTitle(quest?.title() ?: tr("Starting the queue"))
            .setContentText(tr("About %s left", durationLabel(queue.secondsLeft(quests))))
            .addAction(0, tr("Pause"), action(ACTION_PAUSE)).addAction(0, tr("Stop"), action(ACTION_STOP))
        if (quest != null && item != null) builder.setProgress(100, (maxOf(item.value, quest.progress) / quest.target * 100).toInt().coerceIn(0, 100), false)
        return builder.build()
    }

    private fun base(channel: String) = NotificationCompat.Builder(this, channel)
        .setSmallIcon(R.drawable.nonquest_mark_mono)
        .setColor(getColor(R.color.brand))
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))

    private fun action(name: String): PendingIntent =
        PendingIntent.getForegroundService(this, name.hashCode(), Intent(this, QueueService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)

    companion object {
        private const val PROGRESS = "queue"
        private const val DONE = "queue_done"
        private const val PROGRESS_ID = 1
        private const val DONE_ID = 2
        private const val ACTION_PAUSE = "pause"
        private const val ACTION_STOP = "stop"
        private const val MAX_AWAKE_MS = 6 * 60 * 60 * 1000L

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, QueueService::class.java)) }
        }
    }
}
