package com.nonquest.app

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.ImageDecoderDecoder
import com.nonquest.app.accounts.AccountStore
import com.nonquest.app.discord.DiscordSession
import com.nonquest.app.discord.PageKeeper
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.i18n.tr
import com.nonquest.app.notice.Alarms
import com.nonquest.app.notice.Channel
import com.nonquest.app.notice.Destination
import com.nonquest.app.notice.Notices
import com.nonquest.app.notice.nextReminder
import com.nonquest.app.quests.AchievementRunner
import com.nonquest.app.quests.ActivityDesk
import com.nonquest.app.quests.ActivityStore
import com.nonquest.app.quests.DiscordsaysClient
import com.nonquest.app.quests.GlobalQuestStore
import com.nonquest.app.quests.GlobalQuestWatcher
import com.nonquest.app.quests.nextGlobalPollAt
import com.nonquest.app.queue.QuestDesk
import com.nonquest.app.queue.QuestQueue
import com.nonquest.app.queue.QueuePhase
import com.nonquest.app.queue.QueueService
import com.nonquest.app.queue.QueueStore
import com.nonquest.app.queue.WakeSleeper
import com.nonquest.app.status.GameLibrary
import com.nonquest.app.status.GameWatcher
import com.nonquest.app.status.MusicWatcher
import com.nonquest.app.status.StatusDesk
import com.nonquest.app.status.StatusService
import com.nonquest.app.status.StatusStore
import com.nonquest.app.update.Updater
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class NonquestApp : Application(), ImageLoaderFactory {
    val prefs by lazy { AppPrefs(this) }
    val accounts by lazy { AccountStore(this) }
    val session by lazy { DiscordSession(this, accounts) }
    private val queueStore by lazy { QueueStore(this) }
    private val scope = MainScope()
    internal val sleeper by lazy { WakeSleeper(this) }
    val queue by lazy {
        QuestQueue(session, scope, System::currentTimeMillis, { queueStore.save(accounts.accounts.value.activeId, it) }, { prefs.videoSpeed.value }, sleeper::sleep)
    }

    val desk by lazy { QuestDesk(queue, activities) }
    val status by lazy { GameLibrary(this, scope).let { StatusDesk(session, accounts, StatusStore(this), BuildConfig.DISCORD_APPLICATION_ID, it, GameWatcher(this, it), MusicWatcher(this), queue.state.map { state -> state.phase == QueuePhase.RUNNING }, scope, System::currentTimeMillis) } }
    val updater by lazy { Updater(this, prefs, scope) }
    val notices by lazy { Notices(this) }
    val globalQuests by lazy { GlobalQuestWatcher(prefs, GlobalQuestStore(this), notices) }
    val achievements by lazy { AchievementRunner(session, DiscordsaysClient) }
    private val activities by lazy {
        ActivityDesk(achievements, ActivityStore(this), scope, { accounts.accounts.value.active }) { running ->
            session.keepPageRunning(PageKeeper.ACTIVITY, running)
            if (!running) session.refresh()
        }
    }
    private val alarms by lazy { Alarms(this) }

    /** What a tapped notification asked for. The navigation takes it from here. */
    val request = MutableStateFlow<Destination?>(null)
    private val visible = MutableStateFlow(false)

    /** Avatar decorations move. Android can play them itself from version 9 on, and older phones show the first frame. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components { if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) }
        .build()

    override fun onCreate() {
        super.onCreate()
        AppLanguage.current = prefs.language
        notices.createChannels()
        registerActivityLifecycleCallbacks(VisibilityWatcher { visible.value = it })
        queue.enrollLimit = session::limitEnrolling
        scope.launch {
            accounts.accounts.collect { all ->
                globalQuests.keepOnlyAccounts(all.list.map { it.id }.toSet())
            }
        }
        scope.launch {
            accounts.accounts.map { it.activeId }.distinctUntilChanged().collect {
                desk.clear()
                globalQuests.clearAccountContext()
                queue.restore(queueStore.load(it))
            }
        }
        scope.launch {
            session.state.map { it.phase }.distinctUntilChanged().collect { phase ->
                if (phase == SessionPhase.SIGNED_OUT || phase == SessionPhase.UNSUPPORTED) queue.pause(QuestQueue.SIGN_IN_NOTICE)
                if (phase == SessionPhase.SIGNED_OUT) {
                    status.signedOut()
                    globalQuests.clearAccountContext(accounts.accounts.value.activeId)
                }
            }
        }
        scope.launch {
            session.state.map { it.userId }.distinctUntilChanged().collect { if (it.isNotBlank()) { queue.bindUser(it); status.bindUser(it) } }
        }
        scope.launch { visible.collect { if (it) status.windowOpened() } }
        scope.launch {
            combine(visible, prefs.globalQuestsEnabled) { shown, on -> shown && on }.distinctUntilChanged().collect { wanted ->
                val known = globalQuests.state.value
                if (wanted && (known.quests.isEmpty() || System.currentTimeMillis() - known.syncedAt > GLOBAL_FRESH_MS)) {
                    globalQuests.refresh()
                    planAlarms()
                }
            }
        }
        scope.launch {
            status.running.collect { on ->
                session.keepPageRunning(PageKeeper.STATUS, on)
                if (on) StatusService.start(this@NonquestApp)
            }
        }
        scope.launch {
            queue.state.map { it.phase == QueuePhase.RUNNING }.distinctUntilChanged().collect { running ->
                session.keepPageRunning(PageKeeper.QUEUE, running)
                if (running) QueueService.start(this@NonquestApp)
            }
        }
        scope.launch {
            combine(visible, queue.state.map { it.resumeAt }) { shown, at -> shown to at }.distinctUntilChanged().collectLatest { (shown, at) ->
                if (shown) notices.cancel(Notices.REWARDS_ID)
                if (shown && at > 0) resumeWhenAllowed(at)
                // The app was left before the queue could go on, so the notification still has to come.
                if (!shown && at in 1..System.currentTimeMillis()) alarms.set(Alarms.Kind.JOIN_AGAIN, System.currentTimeMillis() + 60_000)
            }
        }
        scope.launch {
            session.state.map { Triple(it.phase, it.syncedAt, it.quests) }.distinctUntilChanged().collect { (phase, syncedAt, quests) ->
                if (phase == SessionPhase.SIGNED_IN && syncedAt != null) {
                    globalQuests.noteAccountQuests(accounts.accounts.value.activeId, quests, notify = !visible.value)
                }
            }
        }
        scope.launch {
            combine(
                accounts.accounts.map { all -> all.list.map { Triple(it.signedIn, it.rewardUntil, it.remindedOf) } },
                queue.state.map { it.resumeAt },
                prefs.globalQuestsEnabled,
                ::Triple
            ).distinctUntilChanged().collect { planAlarms() }
        }
    }

    /** Runs apart from any screen, because a stopped refresh would look as if it never ends. */
    fun refreshGlobalQuests() {
        scope.launch {
            globalQuests.refresh(notify = false)
            planAlarms()
        }
    }

    suspend fun refreshGlobalQuestsInBackground(timeoutMs: Int) {
        if (!prefs.globalQuestsEnabled.value) return
        globalQuests.refresh(timeoutMs = timeoutMs, notify = true, flush = true)
    }

    /** The app is open, so the queue goes on by itself. Otherwise [remindToJoin] brings the user back. */
    private suspend fun resumeWhenAllowed(at: Long) {
        delay((at - System.currentTimeMillis()).coerceAtLeast(0) + 1_000)
        session.state.first { it.phase == SessionPhase.SIGNED_IN && it.syncedAt != null }
        notices.cancel(Notices.QUEUE_ID)
        queue.resume()
    }

    fun remindToJoin() {
        val waiting = queueStore.load(accounts.accounts.value.activeId)
        if (visible.value || waiting.resumeAt == 0L || waiting.phase != QueuePhase.PAUSED) return
        notices.news(Notices.QUEUE_ID, Channel.QUEUE, Destination.QUEUE, tr("You can join quests again"), tr("Tap to go on with the queue."))
    }

    /** Alarms are gone after a restart or an update, and one of them may be overdue. */
    fun restoreAlarms() {
        planAlarms()
        if (queueStore.load(accounts.accounts.value.activeId).resumeAt in 1..System.currentTimeMillis()) remindToJoin()
    }

    fun planAlarms() {
        val now = System.currentTimeMillis()
        val all = accounts.accounts.value
        val joinAt = queueStore.load(all.activeId).resumeAt
        // An alarm that is a little late is still on its way, so only a queue that no longer waits cancels it.
        if (joinAt == 0L || joinAt > now) alarms.set(Alarms.Kind.JOIN_AGAIN, joinAt.takeIf { it > 0 })
        alarms.set(Alarms.Kind.REWARDS, nextReminder(all.list, now))
        alarms.set(Alarms.Kind.GLOBAL_QUESTS, nextGlobalPollAt(prefs.globalQuestsEnabled.value, globalQuests.state.value.syncedAt, now))
    }

    private companion object {
        const val GLOBAL_FRESH_MS = 30 * 60_000L
    }
}

private class VisibilityWatcher(private val onChange: (Boolean) -> Unit) : Application.ActivityLifecycleCallbacks {
    private var started = 0
    override fun onActivityStarted(activity: Activity) = onChange(++started > 0)
    override fun onActivityStopped(activity: Activity) = onChange(--started > 0)
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
