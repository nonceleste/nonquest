package com.nonquest.app.accounts

import com.nonquest.app.quests.ClaimPlace
import kotlinx.serialization.Serializable

const val MAX_NAME_CHARS = 30

/** [id] is also the name of the WebView profile that keeps this account's cookies and storage apart from the others. */
@Serializable
data class Account(
    val id: String,
    val name: String,
    /** The display name on Discord, and below it the one that is unique there. */
    val userName: String = "",
    val handle: String = "",
    val signedIn: Boolean = false,
    val lastSyncedAt: Long? = null,
    val avatar: String = "",
    val decoration: String = "",
    val banner: String = "",
    val bannerColor: String = "",
    /** How many quests Discord listed at the last sync. Null until it listed any, so nothing is ever guessed. */
    val readyQuests: Int? = null,
    val openQuests: Int? = null,
    val orbs: Int? = null,
    /** The earliest deadline among the rewards that wait here, and the deadline a reminder was shown for. */
    val rewardUntil: Long? = null,
    val remindedOf: Long? = null,
    /** Null asks at the next claim. */
    val claimPlace: ClaimPlace? = null
) {
    /** The name on Discord, unless the user gave the profile a name of their own. */
    val title: String get() = if (userName.isNotBlank() && DEFAULT_NAME.matches(name)) userName else name
}

private val DEFAULT_NAME = Regex("Profile \\d+")

@Serializable
data class Accounts(val list: List<Account>, val activeId: String, val pendingDelete: Set<String> = emptySet()) {
    val active: Account get() = list.first { it.id == activeId }
    /** The Orbs of every account that was read. Null for a single one, whose own page shows them already. */
    val totalOrbs: Int? get() = list.filter { it.signedIn }.mapNotNull { it.orbs }.takeIf { it.size > 1 }?.sum()
    val others: List<Account> get() = list.filter { it.id != activeId }

    fun isValid(): Boolean = list.any { it.id == activeId } && list.map { it.id }.toSet().size == list.size

    fun suggestedName(): String {
        val taken = list.map { it.name }.toSet()
        return generateSequence(1) { it + 1 }.map { "Profile $it" }.first { it !in taken }
    }

    fun add(id: String, name: String): Accounts {
        require(list.none { it.id == id })
        return copy(list = list + Account(id, cleanName(name) ?: suggestedName()), activeId = id)
    }

    fun rename(id: String, name: String): Accounts = cleanName(name)?.let { clean -> update(id) { it.copy(name = clean) } } ?: this

    fun update(id: String, change: (Account) -> Account): Accounts = copy(list = list.map { if (it.id == id) change(it) else it })

    fun activate(id: String): Accounts = if (list.any { it.id == id }) copy(activeId = id) else this

    /** Earlier versions had one answer for all profiles. */
    fun withClaimPlace(shared: ClaimPlace): Accounts = copy(list = list.map { it.copy(claimPlace = it.claimPlace ?: shared) })

    /** The last profile stays, because the app always needs one to sign in with. */
    fun remove(id: String): Accounts {
        val left = list.filter { it.id != id }
        if (left.isEmpty() || left.size == list.size) return this
        return copy(list = left, activeId = if (activeId == id) left.first().id else activeId, pendingDelete = pendingDelete + id)
    }

    companion object {
        fun first(id: String, signedIn: Boolean) = Accounts(listOf(Account(id, "Profile 1", signedIn = signedIn)), id)

        fun cleanName(raw: String): String? = raw.trim().take(MAX_NAME_CHARS).trim().ifEmpty { null }
    }
}
