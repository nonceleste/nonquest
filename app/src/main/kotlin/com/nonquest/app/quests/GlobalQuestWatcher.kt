package com.nonquest.app.quests

import com.nonquest.app.AppPrefs
import com.nonquest.app.i18n.tr
import com.nonquest.app.notice.Channel
import com.nonquest.app.notice.Destination
import com.nonquest.app.notice.Notices
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex

/**
 * Tracks the public community quest catalog independently from any signed-in account.
 * Disabled by default. Sends no Discord token, cookies, or account data.
 * Only notifies for non-expired quests available in the user's country or confirmed on the active account.
 */
class GlobalQuestWatcher(
    private val prefs: AppPrefs,
    private val store: GlobalQuestStore,
    private val notices: Notices,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val _state = MutableStateFlow(GlobalCatalogState(syncedAt = store.syncedAt))
    val state: StateFlow<GlobalCatalogState> = _state.asStateFlow()

    private val lock = Mutex()
    private val stateLock = Any()
    private var lastQuests: List<GlobalQuest> = emptyList()
    private var lastRegions: Map<String, RegionRule> = emptyMap()
    private var accountQuestIds: Set<String> = emptySet()

    suspend fun refresh(force: Boolean = false, timeoutMs: Int = 20_000, notify: Boolean = true, flush: Boolean = false): List<GlobalQuest> {
        if (!force && !prefs.globalQuestsEnabled.value) return emptyList()
        if (!lock.tryLock()) return emptyList()
        _state.update { it.copy(refreshing = true, warning = null) }
        return try {
            val (questsRes, regionsRes) = coroutineScope {
                val q = async { GlobalQuestFeed.fetchQuests(timeoutMs) }
                val r = async { GlobalQuestFeed.fetchRegions(timeoutMs) }
                q.await() to r.await()
            }
            val now = clock()
            val warnings = mutableListOf<String>()
            questsRes.onSuccess { lastQuests = it }.onFailure { warnings += "quests" }
            regionsRes.onSuccess { lastRegions = it }.onFailure { warnings += "regions" }
            val merged = mergeGlobalCatalog(lastQuests, lastRegions, now)
            val country = prefs.effectiveGlobalQuestCountry()
            val (fresh, toAlert) = synchronized(stateLock) {
                val detected = if (questsRes.isSuccess && regionsRes.isSuccess && (store.seeded || merged.isNotEmpty())) {
                    val (nextSeen, found) = detectNewSupportedQuests(merged, store.seenIds, store.seeded, country, now, accountQuestIds)
                    store.seenIds = nextSeen
                    store.seeded = true
                    store.syncedAt = now
                    found
                } else {
                    emptyList()
                }
                val knownNotified = store.notifiedIds
                val knownSet = knownNotified.toSet()
                val unseen = detected.filter { it.id !in knownSet }
                if (unseen.isNotEmpty()) store.notifiedIds = unseen.map { it.id } + knownNotified
                if (flush) store.flush()
                detected to unseen
            }
            _state.value = GlobalCatalogState(
                quests = merged,
                syncedAt = store.syncedAt,
                warning = warnings.takeIf { it.isNotEmpty() }?.let { tr("Could not refresh the global quest list.") },
                refreshing = false
            )
            if (notify && toAlert.isNotEmpty() && prefs.globalQuestsEnabled.value && notices.allowed) {
                notifyNames(toAlert.map { it.name }, Destination.NEW_QUESTS)
            }
            fresh
        } finally {
            _state.update { it.copy(refreshing = false) }
            lock.unlock()
        }
    }

    /** Records quests delivered by Discord for [accountId] and notifies for newly arrived ones when [notify] is true. */
    fun noteAccountQuests(accountId: String, quests: List<Quest>, notify: Boolean) {
        if (accountId.isBlank()) return
        val now = clock()
        val toAlert = synchronized(stateLock) {
            val activeIds = quests.filter { it.expiresAt == 0L || it.expiresAt > now }.map { it.id }
            accountQuestIds = activeIds.toSet()
            val seeded = store.accountSeeded(accountId)
            val (nextSeen, fresh) = detectNewAccountQuests(quests, store.accountSeenIds(accountId), seeded, now)
            store.setAccountSeenIds(accountId, nextSeen)
            if (!seeded) {
                store.setAccountSeeded(accountId, true)
                if (activeIds.isNotEmpty()) store.notifiedIds = activeIds + store.notifiedIds
                return@synchronized emptyList()
            }
            val knownNotified = store.notifiedIds
            val knownSet = knownNotified.toSet()
            val unseen = fresh.filter { it.id !in knownSet }
            // Mark all active quests seen on the account as known so later global catalog indexing will not double-alert.
            val markIds = (unseen.map { it.id } + activeIds).distinct()
            if (markIds.isNotEmpty()) store.notifiedIds = markIds + knownNotified
            if (notify) unseen else emptyList()
        }
        if (toAlert.isNotEmpty() && notices.allowed) {
            notifyNames(toAlert.map { it.name }, Destination.HOME)
        }
    }

    fun clearAccountContext(accountId: String? = null) {
        synchronized(stateLock) {
            accountQuestIds = emptySet()
            if (accountId != null) store.clearAccount(accountId)
        }
    }

    fun keepOnlyAccounts(accountIds: Set<String>) {
        synchronized(stateLock) { store.keepOnlyAccounts(accountIds) }
    }

    private fun notifyNames(names: List<String>, destination: Destination) {
        val title = if (names.size == 1) tr("New quest available") else tr("%s new quests available", names.size)
        val body = if (names.size == 1) names.first() else tr("%s and more", names.first())
        notices.news(Notices.NEW_QUESTS_ID, Channel.NEW_QUESTS, destination, title, body)
    }
}
