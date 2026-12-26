package com.nonquest.app.notice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.annotation.LayoutRes
import androidx.core.app.NotificationCompat
import com.nonquest.app.MainActivity
import com.nonquest.app.R
import com.nonquest.app.i18n.tr

/** What a tap on a notification opens. The name is the action of the intent. */
enum class Destination { HOME, REWARDS, QUEUE, NEW_QUESTS }

enum class Channel(val id: String, val label: String, val importance: Int) {
    PROGRESS("queue", "Queue progress", NotificationManager.IMPORTANCE_LOW),
    QUEUE("queue_done", "Queue finished", NotificationManager.IMPORTANCE_DEFAULT),
    REWARDS("rewards", "Reward reminders", NotificationManager.IMPORTANCE_DEFAULT),
    NEW_QUESTS("new_quests", "New quests", NotificationManager.IMPORTANCE_DEFAULT),
    STATUS("status", "Discord status", NotificationManager.IMPORTANCE_LOW)
}

class Notices(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    val allowed: Boolean get() = manager.areNotificationsEnabled()

    fun openSettings() = context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )

    fun createChannels() = manager.createNotificationChannels(Channel.entries.map { NotificationChannel(it.id, tr(it.label), it.importance) })

    fun builder(channel: Channel, opens: Destination): NotificationCompat.Builder = NotificationCompat.Builder(context, channel.id)
        .setSmallIcon(R.drawable.nonquest_mark_mono)
        .setColor(context.getColor(R.color.notif_accent))
        .setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).setAction(opens.name), PendingIntent.FLAG_IMMUTABLE))

    /** Large headline, one line below it, and the logo on the right. */
    fun card(builder: NotificationCompat.Builder, headline: String, text: String, @ColorRes color: Int, status: String? = null): Notification = builder
        .setContentTitle(headline).setContentText(text)
        .setStyle(NotificationCompat.DecoratedCustomViewStyle())
        .setCustomContentView(views(R.layout.notif_collapsed, headline, status ?: text, color))
        .setCustomBigContentView(views(R.layout.notif_expanded, headline, text, color).apply {
            setViewVisibility(R.id.notif_status, if (status == null) View.GONE else View.VISIBLE)
            setTextViewText(R.id.notif_status, status)
        })
        .build()

    private fun views(@LayoutRes layout: Int, headline: String, text: String, @ColorRes color: Int) = RemoteViews(context.packageName, layout).apply {
        setTextViewText(R.id.notif_headline, headline)
        setTextViewText(R.id.notif_subtitle, text)
        if (Build.VERSION.SDK_INT >= 31) setColor(R.id.notif_headline, "setTextColor", color) else setTextColor(R.id.notif_headline, context.getColor(color))
    }

    fun news(id: Int, channel: Channel, opens: Destination, title: String, text: String, @ColorRes color: Int = R.color.notif_timer_calm) =
        show(id, card(builder(channel, opens).setAutoCancel(true), title, text, color))

    fun show(id: Int, notification: Notification) = manager.notify(id, notification)

    fun cancel(vararg ids: Int) = ids.forEach(manager::cancel)

    companion object {
        const val PROGRESS_ID = 1
        const val QUEUE_ID = 2

        /** Finished quests and reminders share a place. Android stacks two notifications, and a tap on the stack leads nowhere. */
        const val REWARDS_ID = 3
        const val STATUS_ID = 4
        const val NEW_QUESTS_ID = 5
    }
}
