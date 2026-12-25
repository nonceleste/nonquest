package com.nonquest.app.status

import com.nonquest.app.accounts.Accounts
import com.nonquest.app.accounts.AccountStore
import com.nonquest.app.discord.DiscordSession
import com.nonquest.app.discord.DiscordStatus
import com.nonquest.app.discord.PageMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class StatusPhase { OFF, INCOMPLETE, WAITING, STARTING, SHOWN, HIDDEN, FAILED }

enum class PhotoPhase { IDLE, SENDING, FAILED }

/** Owns the status of the active profile: its settings, and when the page gets a new one. */
class StatusDesk(
    private val session: DiscordSession,
    private val accounts: AccountStore,
    private val store: StatusStore,
    private val applicationId: String,
    val library: GameLibrary,
    val watcher: GameWatcher,
    private val questsRun: Flow<Boolean>,
    private val scope: CoroutineScope,
    private val clock: () -> Long
) {
    /** A build without an application of its own on Discord cannot show a status. */
    val available: Boolean = isApplicationId(applicationId)

    private data class Open(val profile: String, val settings: StatusSettings)

    private val open = MutableStateFlow(accounts.accounts.value.activeId.let { Open(it, store.load(it)) })
    val settings: StateFlow<StatusSettings> = open.map { it.settings }.stateIn(scope, SharingStarted.Eagerly, open.value.settings)

    private val startedAt = MutableStateFlow(clock())
    private val detected = MutableStateFlow<ShownGame?>(null)

    /** When the quests began to run, or null while none run. */
    private val questsSince = MutableStateFlow<Long?>(null)

    val promoting: StateFlow<Boolean> = combine(open, questsSince) { (_, settings), since -> settings.showsNonquest(since != null) }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val shown: StateFlow<ShownGame> = combine(open, startedAt, detected, questsSince) { (_, settings), since, playing, quests ->
        playing ?: if (quests != null && settings.showsNonquest(true)) ShownGame(NONQUEST_STATUS, quests) else ShownGame(settings.game, since)
    }
        .stateIn(scope, SharingStarted.Eagerly, ShownGame(open.value.settings.game, startedAt.value))

    /** Without the window of the app Discord's page cannot run, so a status starts only once the app was opened. */
    private val windowOpen = MutableStateFlow(false)

    private val detecting = combine(open, watcher.allowed) { (_, settings), allowed -> settings.detectGames && allowed }

    /** The user wants a status, and there is something to show or a game to wait for. */
    private val ownActive: StateFlow<Boolean> = combine(open, detecting, windowOpen, accounts.accounts) { (profile, settings), detect, window, all ->
        settings.enabled && (settings.isComplete || detect) && canShow(profile, window, all)
    }.stateIn(scope, SharingStarted.Eagerly, false)

    private val active: StateFlow<Boolean> = combine(ownActive, promoting, open, windowOpen, accounts.accounts) { own, promote, (profile, _), window, all ->
        own || (promote && canShow(profile, window, all))
    }.stateIn(scope, SharingStarted.Eagerly, false)

    private fun canShow(profile: String, window: Boolean, all: Accounts) = available && window && all.active.signedIn && all.activeId == profile

    /** Null while no status should show. */
    val wanted: StateFlow<DiscordStatus?> = combine(active, shown) { on, shown -> if (on) shown.toDiscord(applicationId) else null }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val phase: StateFlow<StatusPhase> = combine(settings, detecting, wanted, session.statusReport, ::phaseOf).stateIn(scope, SharingStarted.Eagerly, StatusPhase.OFF)

    val report: StateFlow<PageMessage.Status?> = session.statusReport

    private val _running = MutableStateFlow(false)

    /** Also true for a moment after the end, so Discord still hears that the status is gone. */
    val running: StateFlow<Boolean> = _running.asStateFlow()
    private var sent = false
    private var pickJob: kotlinx.coroutines.Job? = null
    private var photoJob: kotlinx.coroutines.Job? = null

    init {
        scope.launch {
            questsRun.distinctUntilChanged().collect { questsSince.value = if (it) clock() else null }
        }
        scope.launch {
            combine(ownActive, detecting) { on, detect -> on && detect }.distinctUntilChanged().collectLatest { watch ->
                if (watch) watchGames() else detected.value = null
            }
        }
        scope.launch {
            accounts.accounts.collect { all ->
                store.keepOnly(all.list.map { it.id }.toSet())
                if (all.activeId == open.value.profile) return@collect
                pickJob?.cancel()
                photoJob?.cancel()
                _photo.value = PhotoPhase.IDLE
                startedAt.value = clock()
                open.value = Open(all.activeId, store.load(all.activeId))
            }
        }
        scope.launch {
            combine(active, wanted, session.pageLoads, ::Triple).distinctUntilChanged().collectLatest { (on, status, _) ->
                if (on) _running.value = true
                if (status == null) {
                    if (sent) {
                        sent = false
                        session.showStatus(null)
                        if (!on) delay(FAREWELL_MS)
                    }
                    if (!on) _running.value = false
                    return@collectLatest
                }
                if (sent) delay(EDIT_PAUSE_MS)
                while (!session.showStatus(status)) delay(PAGE_POLL_MS)
                sent = true
            }
        }
    }

    private suspend fun watchGames() {
        library.load()
        while (true) {
            val found = watcher.current(clock())
            detected.value = found?.let { (game, play) -> ShownGame(library.described(game).toStatus(open.value.settings.game), play.since, detected = true) }
            delay(WATCH_MS)
        }
    }

    /** Fills in a game from the list. The old lines belonged to another game. */
    private fun pick(name: String, image: String) {
        edit { it.copy(game = it.game.copy(kind = StatusKind.PLAYING, name = name.take(MAX_LINE_CHARS), first = "", second = "")) }
        setImage(image)
    }

    fun pick(game: Game) {
        val profile = open.value.profile
        dropPhoto()
        pickJob?.cancel()
        pickJob = scope.launch {
            val art = library.artOf(game)
            if (open.value.profile == profile) pick(game.name, art)
        }
    }

    fun pick(game: PhoneGame) {
        val profile = open.value.profile
        dropPhoto()
        pickJob?.cancel()
        pickJob = scope.launch {
            val described = library.described(game)
            if (open.value.profile == profile) pick(described.name, described.image)
        }
    }

    private val _photo = MutableStateFlow(PhotoPhase.IDLE)
    val photo: StateFlow<PhotoPhase> = _photo.asStateFlow()

    /** A photo still on its way would replace whatever the user chose after it. */
    private fun dropPhoto() {
        photoJob?.cancel()
        _photo.value = PhotoPhase.IDLE
    }

    /** Discord shows only pictures from the internet, so the photo goes to a public host first. The user agreed to that when they chose it. */
    fun usePhoto(png: ByteArray) {
        photoJob?.cancel()
        _photo.value = PhotoPhase.SENDING
        val profile = open.value.profile
        photoJob = scope.launch {
            val address = withContext(Dispatchers.IO) { Web.sharePhoto(png) }
            if (open.value.profile != profile) return@launch
            if (address != null) setImage(address)
            _photo.value = if (address == null) PhotoPhase.FAILED else PhotoPhase.IDLE
        }
    }

    fun setImage(image: String) {
        if (_photo.value == PhotoPhase.FAILED) _photo.value = PhotoPhase.IDLE
        edit { it.copy(game = it.game.copy(image = image)) }
    }

    /** Only what the user filled in. The switches stay. */
    fun reset() {
        pickJob?.cancel()
        dropPhoto()
        setImage("")
        edit { it.copy(game = GameStatus()) }
    }

    fun edit(change: (StatusSettings) -> StatusSettings) {
        val (profile, before) = open.value
        val next = change(before)
        if (next == before) return
        store.save(profile, next)
        if (next.enabled && !before.enabled) startedAt.value = clock()
        open.value = Open(profile, next)
    }

    /** Off means that nothing shows, so nonquest does not come back with the next quest either. */
    fun turnOff() {
        val questsRun = questsSince.value != null
        edit { it.copy(enabled = false, promote = if (questsRun && it.promote == true) false else it.promote) }
    }

    /** The next sign in may be another account, whose owner did not agree to anything yet. */
    fun signedOut() = edit { it.copy(enabled = false, accepted = false, promote = null, userId = "") }

    fun bindUser(userId: String) = edit { it.boundTo(userId) }

    fun windowOpened() {
        watcher.refreshAccess()
        windowOpen.value = true
    }

    fun windowClosed() {
        windowOpen.value = false
    }

    private companion object {
        const val EDIT_PAUSE_MS = 1_500L
        const val PAGE_POLL_MS = 1_000L
        const val FAREWELL_MS = 3_000L
        const val WATCH_MS = 5_000L
    }
}

fun phaseOf(settings: StatusSettings, detecting: Boolean, wanted: DiscordStatus?, report: PageMessage.Status?): StatusPhase = when {
    !settings.enabled && wanted == null -> StatusPhase.OFF
    !settings.isComplete && !detecting && wanted == null -> StatusPhase.INCOMPLETE
    !settings.isComplete && wanted == null -> StatusPhase.WAITING
    wanted == null || report == null -> StatusPhase.STARTING
    report.state == "shown" -> StatusPhase.SHOWN
    report.state == "hidden" -> StatusPhase.HIDDEN
    else -> StatusPhase.FAILED
}
