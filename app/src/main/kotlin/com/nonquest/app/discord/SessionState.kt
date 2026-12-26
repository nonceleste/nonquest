package com.nonquest.app.discord

import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.Quest

enum class SessionPhase { IDLE, LOADING, SIGNED_OUT, SIGNED_IN, UNSUPPORTED }

data class SessionState(
    val phase: SessionPhase = SessionPhase.IDLE,
    val userId: String = "",
    val userName: String = "",
    val handle: String = "",
    val avatar: String = "",
    val decoration: String = "",
    val nitro: Boolean = false,
    val orbs: Int = -1,
    val enrollBlockedUntil: Long = 0,
    val suspendedUntil: Long = 0,
    val quests: List<Quest> = emptyList(),
    val syncedAt: Long? = null,
    val refreshing: Boolean = false,
    val problem: String? = null
)

fun SessionState.reduce(message: PageMessage, now: Long): SessionState = when (message) {
    is PageMessage.Session -> when (message.state) {
        "signed_out" -> SessionState(phase = SessionPhase.SIGNED_OUT)
        "unsupported" -> copy(phase = SessionPhase.UNSUPPORTED, refreshing = false, problem = "Discord changed its page. nonquest needs an update.")
        "waiting" -> copy(refreshing = false, problem = "Discord is not answering yet. Check your connection.")
        "signed_in" -> {
            val kept = if (userId == message.userId) this else SessionState()
            kept.copy(phase = SessionPhase.SIGNED_IN, userId = message.userId, userName = message.userName, handle = message.handle, avatar = message.avatar, decoration = message.decoration, nitro = message.nitro, problem = null)
        }
        else -> this
    }
    // Discord names the join limit only when it refuses a join. The quest list still says there is none.
    is PageMessage.Quests ->
        if (phase == SessionPhase.SIGNED_IN) copy(quests = message.quests, orbs = if (message.orbs < 0) orbs else message.orbs, enrollBlockedUntil = maxOf(enrollBlockedUntil, message.enrollBlockedUntil), suspendedUntil = message.suspendedUntil, syncedAt = now, refreshing = false, problem = null) else this
    PageMessage.OpenPanel, is PageMessage.Reply, is PageMessage.Claim, is PageMessage.Status, is PageMessage.OAuth -> this
    is PageMessage.Error -> copy(
        refreshing = false,
        problem = when (message.status) {
            429 -> "Too many requests to Discord. Try again in a minute."
            0 -> "Could not read quests. Check your connection."
            else -> tr("Discord refused the request. Code %s.", message.status)
        }
    )
}
