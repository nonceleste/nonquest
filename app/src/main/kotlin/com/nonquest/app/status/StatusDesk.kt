package com.nonquest.app.status

import com.nonquest.app.accounts.Accounts
import com.nonquest.app.accounts.AccountStore
import com.nonquest.app.discord.DiscordSession
import com.nonquest.app.discord.DiscordStatus
import com.nonquest.app.discord.PageMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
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
import kotlinx.coroutines.withTimeoutOrNull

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
    val music: MusicWatcher,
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
    private val song = MutableStateFlow<Song?>(null)
    private val cover = MutableStateFlow("")
    private val playedSong: Flow<ShownGame?> = combine(song, cover, open) { song, cover, (_, settings) -> song?.toShown(cover, settings.game) }.distinctUntilChanged()

    /** When the quests began to run, or null while none run. */
    private val questsSince = MutableStateFlow<Long?>(null)

    val promoting: StateFlow<Boolean> = combine(open, questsSince) { (_, settings), since -> settings.showsNonquest(since != null) }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val shown: StateFlow<ShownGame> = combine(open, startedAt, detected, questsSince, playedSong) { (_, settings), since, playing, quests, heard ->
        settings.choose(playing, heard, quests, since)
    }
        .stateIn(scope, SharingStarted.Eagerly, open.value.settings.choose(null, null, null, startedAt.value))

    /** Without the window of the app Discord's page cannot run, so a status starts only once the app was opened. */
    private val windowOpen = MutableStateFlow(false)

    private val detecting = combine(open, watcher.allowed) { (_, settings), allowed -> settings.followsGames && allowed }

    private val hearing = combine(open, music.allowed) { (_, settings), allowed -> settings.detectMusic && allowed }

    private val sensing = combine(detecting, hearing) { games, songs -> games || songs }

    /** The user wants a status, and there is something to show or something to wait for. */
    private val ownActive: StateFlow<Boolean> = combine(open, sensing, windowOpen, accounts.accounts) { (profile, settings), detect, window, all ->
        settings.enabled && (settings.isComplete || detect) && canShow(profile, window, all)
    }.stateIn(scope, SharingStarted.Eagerly, false)

    private val active: StateFlow<Boolean> = combine(ownActive, promoting, open, windowOpen, accounts.accounts) { own, promote, (profile, _), window, all ->
        own || (promote && canShow(profile, window, all))
    }.stateIn(scope, SharingStarted.Eagerly, false)

    private fun canShow(profile: String, window: Boolean, all: Accounts) = available && window && all.active.signedIn && all.activeId == profile

    /** Null while no status should show. */
    val wanted: StateFlow<DiscordStatus?> = combine(active, shown) { on, shown -> if (on) shown.toDiscord(applicationId) else null }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val phase: StateFlow<StatusPhase> = combine(settings, sensing, wanted, session.statusReport, ::phaseOf).stateIn(scope, SharingStarted.Eagerly, StatusPhase.OFF)

    val report: StateFlow<PageMessage.Status?> = session.statusReport

    private val _running = MutableStateFlow(false)

    /** Also true for a moment after the end, so Discord still hears that the status is gone. */
    val running: StateFlow<Boolean> = _running.asStateFlow()
    private var sent = false
    private var debounceNext = false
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
            combine(ownActive, hearing) { on, hear -> on && hear }.distinctUntilChanged().collectLatest { listen ->
                if (listen) listen() else song.value = null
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
            combine(active, shown, session.pageLoads) { on, shown, load ->
                Triple(on, if (on) shown.toDiscord(applicationId) else null, load)
            }.distinctUntilChanged().collectLatest { (on, status, _) ->
                val pause = debounceNext
                debounceNext = false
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
                if (sent && pause) delay(EDIT_PAUSE_MS)
                // Said before the page answers, because a song that stops right now must still be taken away.
                sent = true
                while (!session.showStatus(status)) delay(PAGE_POLL_MS)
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

    /** The song shows at once, and its cover follows when it was found. */
    private suspend fun listen() = coroutineScope {
        var search: kotlinx.coroutines.Job? = null
        val events = Channel<Unit>(Channel.CONFLATED)
        val watcher = launch { music.changes().collect { events.trySend(Unit) } }
        try {
            while (true) {
                val next = music.current(open.value.settings, clock())?.steadyAfter(song.value)
                if (next?.track != song.value?.track) {
                    search?.cancel()
                    cover.value = ""
                    search = next?.let { launch { cover.value = music.coverOf(it) } }
                }
                song.value = next
                withTimeoutOrNull(LISTEN_MS) { events.receive() }
            }
        } finally {
            watcher.cancel()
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
        debounceNext = before.enabled && next.enabled && before.game != next.game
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
        music.refreshAccess()
        if (!windowOpen.value) {
            startedAt.value = clock()
            windowOpen.value = true
        }
    }

    fun windowClosed() {
        windowOpen.value = false
    }

    private companion object {
        const val EDIT_PAUSE_MS = 1_500L
        const val PAGE_POLL_MS = 1_000L
        const val FAREWELL_MS = 3_000L
        const val WATCH_MS = 5_000L
        const val LISTEN_MS = 2_500L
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
