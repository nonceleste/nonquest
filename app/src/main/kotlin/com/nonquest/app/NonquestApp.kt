package com.nonquest.app

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.ImageDecoderDecoder
import com.nonquest.app.accounts.AccountStore
import com.nonquest.app.discord.DiscordSession
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.queue.QuestDesk
import com.nonquest.app.queue.QuestQueue
import com.nonquest.app.queue.QueuePhase
import com.nonquest.app.queue.QueueService
import com.nonquest.app.queue.QueueStore
import com.nonquest.app.update.Updater
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class NonquestApp : Application(), ImageLoaderFactory {
    val prefs by lazy { AppPrefs(this) }
    val accounts by lazy { AccountStore(this) }
    val session by lazy { DiscordSession(this, accounts) }
    private val queueStore by lazy { QueueStore(this) }
    private val scope = MainScope()
    val queue by lazy { QuestQueue(session, scope, System::currentTimeMillis) { queueStore.save(accounts.accounts.value.activeId, it) } }

    val desk by lazy { QuestDesk(queue) }
    val updater by lazy { Updater(this, prefs, scope) }

    /** Avatar decorations move. Android can play them itself from version 9 on, and older phones show the first frame. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components { if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) }
        .build()

    override fun onCreate() {
        super.onCreate()
        AppLanguage.current = prefs.language
        queue.enrollLimit = session::limitEnrolling
        scope.launch {
            accounts.accounts.map { it.activeId }.distinctUntilChanged().collect {
                desk.clear()
                queue.restore(queueStore.load(it))
            }
        }
        scope.launch {
            session.state.map { it.phase }.distinctUntilChanged().collect { phase ->
                if (phase == SessionPhase.SIGNED_OUT || phase == SessionPhase.UNSUPPORTED) queue.pause(QuestQueue.SIGN_IN_NOTICE)
            }
        }
        scope.launch {
            queue.state.map { it.phase == QueuePhase.RUNNING }.distinctUntilChanged().collect { running ->
                session.keepPageRunning = running
                if (running) QueueService.start(this@NonquestApp)
            }
        }
    }
}
