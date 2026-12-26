package com.nonquest.app.discord

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.nonquest.app.BuildConfig
import com.nonquest.app.accounts.Account
import com.nonquest.app.accounts.AccountStore
import com.nonquest.app.quests.AchievementDiscord
import com.nonquest.app.quests.visibleAt
import com.nonquest.app.queue.QuestApi
import java.io.ByteArrayInputStream
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ClaimStep { FINDING, MARKED, PRESSED, MISSING }

data class Claim(val id: String, val step: ClaimStep = ClaimStep.FINDING)

class DiscordSession(private val app: Context, private val accounts: AccountStore) : QuestApi, AchievementDiscord {
    private val _state = MutableStateFlow(SessionState())
    override val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val active: Account get() = accounts.accounts.value.active

    private val _panelRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val panelRequests: SharedFlow<Unit> = _panelRequests.asSharedFlow()

    private val _claiming = MutableStateFlow<Claim?>(null)

    /** The quest whose reward the user is claiming on Discord's page. */
    val claiming: StateFlow<Claim?> = _claiming.asStateFlow()
    private var questToShow: String? = null

    private val pending = mutableMapOf<Int, CompletableDeferred<PageMessage.Reply>>()
    private val pendingOAuth = mutableMapOf<Int, CompletableDeferred<PageMessage.OAuth>>()
    private val oauthOrigins = mutableMapOf<String, Pair<Int, String>>()
    private val beatLock = Mutex()
    @Volatile private var pageEpoch = 0
    @Volatile private var syncAfterBeat = false
    private var requestCount = 0
    private var crashedAt = -CRASH_PAUSE_MS
    private var parking: FrameLayout? = null

    private val browserAgent by lazy { desktopSiteAgent(WebSettings.getDefaultUserAgent(app)) }
    private val engine by lazy { asset("engine.js") }
    private val layout by lazy { asset("layout.js") }

    private fun asset(name: String) = app.assets.open(name).bufferedReader().use { it.readText() }
    private val _page = MutableStateFlow<WebView?>(null)
    val page: StateFlow<WebView?> = _page.asStateFlow()

    private val network = app.getSystemService(ConnectivityManager::class.java)
    private var online = network.activeNetwork != null

    // The page cannot tell: WebView always says it is online, and Discord then stops halfway without an error.
    init {
        network.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                online = true
                if (_page.value != null && _state.value.problem != null && _state.value.phase in CONNECTING) open(_claiming.value?.let { questPage(it.id) } ?: DISCORD_HOME)
            }

            override fun onLost(network: Network) {
                online = false
                if (_state.value.phase in CONNECTING) _state.update { it.copy(problem = NO_CONNECTION) }
            }
        }, Handler(Looper.getMainLooper()))
    }

    fun resumeSavedSession() {
        if (_page.value != null) return
        removeDeletedProfiles()
        if (active.signedIn) open()
    }

    fun open(url: String = DISCORD_HOME) {
        require(isDiscordPage(url))
        if (_state.value.phase != SessionPhase.SIGNED_IN) _state.update { it.copy(phase = SessionPhase.LOADING, problem = if (online) null else NO_CONNECTION) }
        obtainPage()?.loadUrl(url)
    }

    /** Kept only until the blank sign-in page is there to take it, and never written down or logged. */
    private val tokenSignIn = TokenSignIn()
    val diagnostics = Diagnostics(mirror = if (BuildConfig.DEBUG) ({ Log.d("nonquest", it) }) else null)
    private val _tokenRefused = MutableStateFlow(false)
    val tokenRefused: StateFlow<Boolean> = _tokenRefused.asStateFlow()

    fun signInWith(token: String) {
        val clean = requireNotNull(cleanToken(token))
        val targetId = active.id
        closePage()
        val id = tokenSignIn.start(clean)
        _tokenRefused.value = false
        _state.value = SessionState(phase = SessionPhase.LOADING)
        diagnostics.record(DiagEvent.SIGN_IN_START)
        wipe(targetId) {
            if (active.id == targetId && tokenSignIn.isCurrent(id)) {
                diagnostics.record(DiagEvent.WIPED)
                open(DISCORD_SIGN_IN)
            }
        }
    }

    /** Opens Discord's page at one quest and marks Discord's own button there. Only the user presses it. */
    fun openQuest(id: String, claim: Boolean) {
        require(id.all(Char::isDigit))
        _claiming.value = if (claim) Claim(id) else null
        if (_page.value?.url?.startsWith(QUEST_HOME) == true && !_loading.value) {
            runOnDiscord("window.__nonquestLayout?.closeDialog();window.__nonquestLayout?.showQuest('$id')")
        } else {
            questToShow = id
            open(questPage(id))
        }
    }

    fun endClaim() {
        _claiming.value = null
        questToShow = null
    }

    private val keepers = PageKeepers { keep -> (_page.value as? DiscordWebView)?.let { applyKeepRunning(it, keep) } }
    val isKeepingPage: Boolean get() = keepers.any

    private fun applyKeepRunning(view: DiscordWebView, keep: Boolean) {
        view.keepRunning = keep
        view.setRendererPriorityPolicy(if (keep) WebView.RENDERER_PRIORITY_IMPORTANT else WebView.RENDERER_PRIORITY_BOUND, !keep)
    }

    /** Set while a queue runs or a status shows, so both go on with the screen off or another app in front. */
    fun keepPageRunning(keeper: PageKeeper, on: Boolean) = keepers.set(keeper, on)

    /** Counts the loads of Discord's page. Each one starts without a status. */
    private val _pageLoads = MutableStateFlow(0)
    val pageLoads: StateFlow<Int> = _pageLoads.asStateFlow()

    private val _statusReport = MutableStateFlow<PageMessage.Status?>(null)

    /** What became of the last status. Null until the page answers. */
    val statusReport: StateFlow<PageMessage.Status?> = _statusReport.asStateFlow()

    /** Null takes the status away. False means the page is not ready for it yet. */
    suspend fun showStatus(status: DiscordStatus?): Boolean {
        _statusReport.value = null
        return ask("window.__nonquestEngine?.status(${status?.let { Json.encodeToString(it) }})")
    }

    fun ensureOpen() {
        if (_page.value?.url == null) open()
    }

    fun refresh() {
        if (_page.value?.url == null || _state.value.phase != SessionPhase.SIGNED_IN) {
            if (_state.value.phase == SessionPhase.SIGNED_OUT) _tokenRefused.value = false
            open()
        } else {
            _state.update { it.copy(refreshing = true) }
            runEngine()
        }
    }

    /** Rewards are claimed on Discord's page, so the list may be old when that page closes. */
    fun refreshAfterPage() {
        val fresh = System.currentTimeMillis() - (_state.value.syncedAt ?: 0) < FRESH_MS
        if (_state.value.phase == SessionPhase.SIGNED_IN && !fresh) runEngine()
    }

    /** Called once per activity with an empty layout behind the app. Closed pages wait there, still in a window. */
    fun useParking(parking: FrameLayout) {
        this.parking = parking
        val existing = _page.value
        if (existing != null) {
            if (existing.parent == null) park(existing)
            (existing as? DiscordWebView)?.let { applyKeepRunning(it, keepers.any) }
        } else if (keepers.any && active.signedIn) {
            open()
        }
    }

    fun dropParking(parking: FrameLayout) {
        if (this.parking !== parking) return
        _page.value?.takeIf { it.parent === parking }?.let { view ->
            parking.removeView(view)
            (view.context as MutableContextWrapper).baseContext = app
        }
        this.parking = null
    }

    fun attach(view: WebView, activity: Activity) {
        (view.parent as? ViewGroup)?.removeView(view)
        (view.context as MutableContextWrapper).baseContext = activity
        // WebView reads the text size once. Discord's cards overlap when it grows much further.
        view.settings.textZoom = (activity.resources.configuration.fontScale * 100).toInt().coerceAtMost(MAX_TEXT_ZOOM)
    }

    fun park(view: WebView) {
        (view.parent as? ViewGroup)?.removeView(view)
        val spot = parking
        (view.context as MutableContextWrapper).baseContext = spot?.context ?: app
        spot?.addView(view)
    }

    fun toggleMenu() = runOnDiscord("window.__nonquestLayout?.toggle()")

    /** Swaps the password fields for the QR code that Discord hides on narrow screens. */
    fun showQr(on: Boolean) = runOnDiscord("window.__nonquestLayout?.showQr($on)")

    override suspend fun enroll(id: String) = request("enroll", id)

    override suspend fun watch(id: String, timestamp: Int) = request("watch", id, "{timestamp:$timestamp}")

    override suspend fun beat(id: String, terminal: Boolean): PageMessage.Reply {
        val originView = _page.value ?: return PageMessage.Reply(0, 0)
        val originEpoch = pageEpoch
        withTimeoutOrNull(REQUEST_MS) {
            while (_page.value === originView && pageEpoch == originEpoch && !askOn(originView, "!!window.__nonquestEngine")) delay(READY_POLL_MS)
        } ?: return PageMessage.Reply(0, 0)
        if (_page.value !== originView || pageEpoch != originEpoch) return PageMessage.Reply(0, 0)
        var shouldSync = false
        try {
            return beatLock.withLock {
                if (_page.value !== originView || pageEpoch != originEpoch) return@withLock PageMessage.Reply(0, 0)
                originView.settings.userAgentString = DISCORD_APP_AGENT
                try {
                    request("beat", id, "{terminal:$terminal}", originView, originEpoch)
                } finally {
                    if (_page.value === originView) originView.settings.userAgentString = browserAgent
                    shouldSync = syncAfterBeat
                    syncAfterBeat = false
                }
            }
        } finally {
            if (shouldSync) runEngine()
        }
    }

    override suspend fun reload() {
        val before = _state.value.syncedAt
        runEngine()
        withTimeoutOrNull(RELOAD_MS) { _state.first { it.syncedAt != before || it.problem != null } }
    }

    fun limitEnrolling(until: Long) = _state.update { it.copy(enrollBlockedUntil = maxOf(it.enrollBlockedUntil, until)) }

    /** The page may be loading, so a request waits until the engine takes it. Status 0 means nothing answered. */
    private suspend fun request(name: String, id: String, args: String = "{}", originView: WebView? = _page.value, originEpoch: Int = pageEpoch): PageMessage.Reply {
        require(id.all(Char::isDigit))
        val targetView = originView ?: return PageMessage.Reply(0, 0)
        val number = ++requestCount
        val answer = CompletableDeferred<PageMessage.Reply>()
        pending[number] = answer
        try {
            return withTimeoutOrNull(REQUEST_MS) {
                while (_page.value === targetView && pageEpoch == originEpoch && !askOn(targetView, "window.__nonquestEngine?.call($number,'$name','$id',$args)")) delay(READY_POLL_MS)
                if (_page.value !== targetView || pageEpoch != originEpoch) PageMessage.Reply(number, 0) else answer.await()
            } ?: PageMessage.Reply(number, 0)
        } finally {
            pending.remove(number)
        }
    }

    private suspend fun ask(script: String): Boolean = askOn(_page.value, script)

    private suspend fun askOn(target: WebView?, script: String): Boolean {
        val view = target?.takeIf { _page.value === it && isDiscordPage(it.url) } ?: return false
        return suspendCancellableCoroutine { waiting ->
            view.evaluateJavascript(script) { if (waiting.isActive) waiting.resume(it == "true") }
        }
    }

    val supportsProfiles: Boolean get() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    fun addAccount(name: String) {
        check(supportsProfiles)
        closePage()
        accounts.change { add("p_" + UUID.randomUUID().toString().replace("-", ""), name) }
        _state.value = SessionState()
    }

    fun switchTo(id: String) {
        if (id == accounts.accounts.value.activeId) return
        closePage()
        accounts.change { activate(id) }
        _state.value = SessionState()
        resumeSavedSession()
    }

    fun signOut() {
        closePage()
        wipe(active.id)
        accounts.change { update(active.id) { Account(it.id, it.name) } }
        _state.value = SessionState(phase = SessionPhase.SIGNED_OUT)
    }

    fun delete(id: String) {
        val wasActive = id == active.id
        if (accounts.accounts.value.list.size < 2) return
        if (wasActive) closePage()
        wipe(id)
        accounts.change { remove(id) }
        if (wasActive) {
            _state.value = SessionState()
            resumeSavedSession()
        }
    }

    private fun wipe(id: String, onDone: (() -> Unit)? = null) {
        val cookies: CookieManager
        if (supportsProfiles) {
            val profile = ProfileStore.getInstance().getOrCreateProfile(id)
            profile.webStorage.deleteAllData()
            cookies = profile.cookieManager
        } else {
            WebStorage.getInstance().deleteAllData()
            cookies = CookieManager.getInstance()
        }
        cookies.removeAllCookies {
            cookies.flush()
            onDone?.invoke()
        }
    }

    /** WebView refuses to delete a profile it has already opened, so the leftover files go at the next start. */
    private fun removeDeletedProfiles() {
        val pending = accounts.accounts.value.pendingDelete
        if (pending.isEmpty() || !supportsProfiles) return
        val gone = pending.filter { id ->
            id == Profile.DEFAULT_PROFILE_NAME || runCatching { ProfileStore.getInstance().deleteProfile(id) }.isSuccess
        }
        accounts.change { copy(pendingDelete = pendingDelete - gone.toSet()) }
    }

    private fun failPending() {
        pending.entries.toList().forEach { (id, deferred) -> deferred.complete(PageMessage.Reply(id, 0)) }
        pending.clear()
    }

    private fun failPendingOAuth() {
        pendingOAuth.entries.toList().forEach { (id, deferred) -> deferred.complete(PageMessage.OAuth(id, ok = false, status = 0, message = "Discord page closed.")) }
        pendingOAuth.clear()
        oauthOrigins.clear()
    }

    private fun closePage() {
        pageEpoch++
        endClaim()
        tokenSignIn.cancel()
        _tokenRefused.value = false
        failPending()
        failPendingOAuth()
        _page.value?.run {
            stopLoading()
            (parent as? ViewGroup)?.removeView(this)
            destroy()
        }
        _page.value = null
        _loading.value = false
    }

    private fun runEngine() {
        if (beatLock.isLocked) {
            syncAfterBeat = true
            return
        }
        runOnDiscord(engine)
    }

    private fun runOnDiscord(script: String) {
        _page.value?.takeIf { isDiscordPage(it.url) }?.evaluateJavascript(script, null)
    }

    override suspend fun oauthSnapshot(appId: String): PageMessage.OAuth {
        val originView = _page.value ?: return PageMessage.OAuth(0, ok = false, status = 0, message = "Discord page is not open.")
        val origin = pageEpoch to active.id
        val reply = requestOAuth("oauthSnapshot", appId, "'$appId'", originView, origin.first)
        if (reply.ok && pageEpoch == origin.first && active.id == origin.second) oauthOrigins[appId] = origin
        return reply
    }

    override suspend fun oauthStart(appId: String): PageMessage.OAuth {
        val origin = oauthOrigins[appId] ?: return PageMessage.OAuth(0, ok = false, status = 0, message = "Could not read existing authorizations.")
        if (pageEpoch != origin.first || active.id != origin.second) return PageMessage.OAuth(0, ok = false, status = 0, message = "Discord account changed.")
        val originView = _page.value ?: return PageMessage.OAuth(0, ok = false, status = 0, message = "Discord page is not open.")
        return requestOAuth("oauthStart", appId, "'$appId'", originView, origin.first)
    }

    override suspend fun oauthRevoke(appId: String, keepIds: Set<String>): PageMessage.OAuth {
        val origin = oauthOrigins.remove(appId) ?: return PageMessage.OAuth(0, ok = false, status = 0, message = "Revoke this app manually in Discord Settings > Authorized Apps.")
        if (pageEpoch != origin.first || active.id != origin.second) return PageMessage.OAuth(0, ok = false, status = 0, message = "Revoke this app manually in Discord Settings > Authorized Apps.")
        val originView = _page.value ?: return PageMessage.OAuth(0, ok = false, status = 0, message = "Revoke this app manually in Discord Settings > Authorized Apps.")
        val cleanKeep = keepIds.filter { it.matches(Regex("^\\d{1,32}$")) }
        val encoded = Json.encodeToString(cleanKeep)
        return requestOAuth("oauthRevoke", appId, "'$appId',$encoded", originView, origin.first)
    }

    private suspend fun requestOAuth(method: String, appId: String, args: String, originView: WebView, originEpoch: Int): PageMessage.OAuth {
        require(appId.matches(Regex("^\\d{17,20}$")))
        val number = ++requestCount
        val answer = CompletableDeferred<PageMessage.OAuth>()
        pendingOAuth[number] = answer
        try {
            return withTimeoutOrNull(REQUEST_MS) {
                while (_page.value === originView && pageEpoch == originEpoch && !askOn(originView, "window.__nonquestEngine?.$method($number,$args)")) delay(READY_POLL_MS)
                if (_page.value !== originView || pageEpoch != originEpoch) PageMessage.OAuth(number, ok = false, status = 0, message = "Discord account changed.") else answer.await()
            } ?: PageMessage.OAuth(number, ok = false, status = 0, message = "Discord did not answer in time.")
        } finally {
            pendingOAuth.remove(number)
        }
    }

    private fun receive(message: PageMessage) {
        if (message is PageMessage.Reply) {
            pending[message.request]?.complete(message)
            return
        }
        if (message is PageMessage.OAuth) {
            pendingOAuth[message.request]?.complete(message)
            return
        }
        if (message == PageMessage.OpenPanel) {
            _panelRequests.tryEmit(Unit)
            return
        }
        if (message is PageMessage.Status) {
            _statusReport.value = message
            return
        }
        if (message is PageMessage.Claim) {
            val step = ClaimStep.entries.find { it.name.equals(message.step, ignoreCase = true) } ?: return
            _claiming.update { if (it?.id == message.id) it.copy(step = step) else it }
            return
        }
        if (!online && message is PageMessage.Session && message.state == "unsupported") return
        val next = _state.value.reduce(message, System.currentTimeMillis())
        if (message is PageMessage.Session) diagnostics.record(DiagEvent.SESSION, next.phase.ordinal)
        if (message is PageMessage.Error) diagnostics.record(DiagEvent.DISCORD_ERROR, message.status)
        tokenSignIn.refused(message, next.phase)?.let { refused ->
            _tokenRefused.value = refused
            diagnostics.record(if (refused) DiagEvent.TOKEN_REFUSED else DiagEvent.TOKEN_OK)
        }
        if (next.phase == SessionPhase.SIGNED_IN) {
            _tokenRefused.value = false
            accounts.change { update(active.id) { it.copy(signedIn = true, userName = next.userName, handle = next.handle, avatar = next.avatar, decoration = next.decoration, lastSyncedAt = next.syncedAt ?: it.lastSyncedAt) } }
            if (message is PageMessage.Quests) {
                val shown = next.quests.visibleAt(System.currentTimeMillis())
                accounts.change { update(active.id) { it.copy(orbs = message.orbs.takeIf { orbs -> orbs >= 0 } ?: it.orbs, banner = message.banner ?: it.banner, bannerColor = if (message.banner == null) it.bannerColor else message.bannerColor, readyQuests = shown.count { quest -> quest.readyToClaim }, openQuests = shown.count { quest -> !quest.completed }, rewardUntil = shown.filter { quest -> quest.readyToClaim && quest.claimUntil > 0 }.minOfOrNull { quest -> quest.claimUntil }) } }
            }
        }
        if (next.phase == SessionPhase.SIGNED_OUT) accounts.change { update(active.id) { it.copy(signedIn = false) } }
        _state.value = next
    }

    private fun obtainPage(): WebView? {
        _page.value?.let { return it }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            _state.value = SessionState(SessionPhase.UNSUPPORTED, problem = "Update Android System WebView, then open nonquest again.")
            return null
        }
        return createPage().also {
            _page.value = it
            park(it)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createPage(): WebView {
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        return DiscordWebView(MutableContextWrapper(app)).apply {
            applyKeepRunning(this, keepers.any)
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            val cookies = if (supportsProfiles) {
                WebViewCompat.setProfile(this, active.id)
                WebViewCompat.getProfile(this).cookieManager
            } else {
                CookieManager.getInstance()
            }
            cookies.setAcceptThirdPartyCookies(this, true)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                useWideViewPort = true
                userAgentString = browserAgent
            }
            WebViewCompat.addWebMessageListener(this, "nonquestBridge", setOf(DISCORD_ORIGIN)) { _, message, _, isMainFrame, _ ->
                if (isMainFrame) PageMessage.parse(message.data)?.let(::receive)
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(this, pageAgentScript(browserAgent), setOf(DISCORD_ORIGIN))
                WebViewCompat.addDocumentStartJavaScript(this, layout, setOf(DISCORD_ORIGIN))
            }
            webViewClient = Client()
            webChromeClient = PlainPosters
        }
    }

    private inner class Client : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (request.isForMainFrame && request.url.toString().startsWith(DISCORD_SIGN_IN)) {
                return WebResourceResponse("text/html", "UTF-8", 200, "OK", emptyMap(), ByteArrayInputStream("<!doctype html><html><body></body></html>".toByteArray()))
            }
            return null
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame || isDiscordPage(request.url.toString())) return false
            if (request.url.scheme == "https" && request.hasGesture()) openInBrowser(view, request.url)
            return true
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            _loading.value = true
            failPending()
            failPendingOAuth()
            // Reloading during a claim brings the page back without the mark.
            _claiming.update { it?.copy(step = ClaimStep.FINDING) }
        }

        override fun onPageFinished(view: WebView, url: String?) {
            if (url?.startsWith(DISCORD_SIGN_IN) == true) {
                val pendingToken = tokenSignIn.take(url)
                if (pendingToken != null) {
                    diagnostics.record(DiagEvent.TOKEN_GIVEN)
                    view.evaluateJavascript(tokenScript(pendingToken)) { result ->
                        if (result != "\"ok\"" && tokenSignIn.failInjection()) {
                            _tokenRefused.value = true
                            diagnostics.record(DiagEvent.TOKEN_INJECT_FAILED)
                            view.loadUrl(DISCORD_HOME)
                        }
                    }
                } else {
                    view.loadUrl(DISCORD_HOME)
                }
                return
            }
            diagnostics.record(DiagEvent.PAGE_LOADED)
            _loading.value = false
            runOnDiscord(layout)
            (questToShow ?: _claiming.value?.id)?.let { runOnDiscord("window.__nonquestLayout?.showQuest('$it')") }
            questToShow = null
            runOnDiscord(engine)
            _pageLoads.update { it + 1 }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) {
                diagnostics.record(DiagEvent.PAGE_ERROR, error.errorCode)
                tokenSignIn.cancel()
                _state.update { it.copy(phase = SessionPhase.IDLE, problem = NO_CONNECTION) }
            }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            diagnostics.record(DiagEvent.RENDERER_GONE)
            closePage()
            _state.update { it.copy(phase = SessionPhase.IDLE, problem = "Android closed the Discord page to free memory. Open it again.") }
            // A page that crashes right after it opened would only crash again.
            val now = SystemClock.elapsedRealtime()
            if (keepers.any && now - crashedAt > CRASH_PAUSE_MS) open()
            crashedAt = now
            return true
        }

        private fun openInBrowser(view: WebView, url: Uri) {
            val intent = Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { view.context.startActivity(intent) }
        }
    }

    /** Android puts a grey play button on every video that has not started, also on Discord's loading animation. */
    private object PlainPosters : WebChromeClient() {
        private val clear = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        override fun getDefaultVideoPoster(): Bitmap = clear
    }

    private companion object {
        const val NO_CONNECTION = "Discord did not load. Check your connection."
        val CONNECTING = setOf(SessionPhase.IDLE, SessionPhase.LOADING, SessionPhase.UNSUPPORTED)
        const val CRASH_PAUSE_MS = 60_000L
        const val REQUEST_MS = 60_000L
        const val RELOAD_MS = 20_000L
        const val READY_POLL_MS = 1_000L
        const val FRESH_MS = 5_000L
        const val MAX_TEXT_ZOOM = 130
    }
}
