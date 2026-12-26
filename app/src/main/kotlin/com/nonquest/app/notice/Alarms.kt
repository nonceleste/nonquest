package com.nonquest.app.notice

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nonquest.app.NonquestApp
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.dateLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Wakes the app for a moment to show a notification. Android does not let it start the queue from there. */
class Alarms(private val context: Context) {
    private val manager = context.getSystemService(AlarmManager::class.java)

    fun set(kind: Kind, at: Long?) {
        val intent = PendingIntent.getBroadcast(context, kind.ordinal, Intent(context, AlarmReceiver::class.java).setAction(kind.name), PendingIntent.FLAG_IMMUTABLE)
        if (at == null) manager.cancel(intent) else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    enum class Kind { JOIN_AGAIN, REWARDS, GLOBAL_QUESTS }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as NonquestApp
        when (intent.action) {
            Alarms.Kind.JOIN_AGAIN.name -> app.remindToJoin()
            Alarms.Kind.REWARDS.name -> remindOfRewards(app)
            Alarms.Kind.GLOBAL_QUESTS.name -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        withTimeoutOrNull(GLOBAL_CHECK_TIMEOUT_MS) { app.refreshGlobalQuestsInBackground(GLOBAL_HTTP_TIMEOUT_MS) }
                    } finally {
                        withContext(NonCancellable + Dispatchers.Main.immediate) { app.planAlarms() }
                        pending.finish()
                    }
                }
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> app.restoreAlarms()
        }
    }

    private fun remindOfRewards(app: NonquestApp) {
        val due = dueReminders(app.accounts.accounts.value.list, System.currentTimeMillis())
        val first = due.minByOrNull { it.rewardUntil ?: Long.MAX_VALUE }
        if (first != null) {
            app.notices.news(
                Notices.REWARDS_ID, Channel.REWARDS, Destination.REWARDS, tr("A reward expires soon"),
                tr("%s: claim it before %s, if you have not yet.", first.title, dateLabel(first.rewardUntil ?: 0))
            )
            app.accounts.change { update(first.id) { it.copy(remindedOf = it.rewardUntil) } }
        }
        app.planAlarms()
    }

    private companion object {
        const val GLOBAL_CHECK_TIMEOUT_MS = 8_000L
        const val GLOBAL_HTTP_TIMEOUT_MS = 7_000
    }
}
