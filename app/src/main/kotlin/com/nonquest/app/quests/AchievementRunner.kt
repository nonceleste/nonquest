package com.nonquest.app.quests

import com.nonquest.app.discord.PageMessage
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

interface AchievementDiscord {
    suspend fun oauthSnapshot(appId: String): PageMessage.OAuth
    suspend fun oauthStart(appId: String): PageMessage.OAuth
    suspend fun oauthRevoke(appId: String, keepIds: Set<String>): PageMessage.OAuth
}

sealed interface AchievementResult {
    data class Completed(val revoked: Int, val cleanupWarning: String? = null) : AchievementResult
    data class Failed(val reason: String, val cleanupWarning: String? = null) : AchievementResult
}

/**
 * Orchestrates ACHIEVEMENT_IN_ACTIVITY with explicit consent, pre-authorize snapshot,
 * native discordsays.com requests, and mandatory OAuth revoke in finally.
 */
class AchievementRunner(
    private val discord: AchievementDiscord,
    private val discordsays: DiscordsaysApi
) {
    suspend fun run(appId: String, questId: String, target: Int, consented: Boolean): AchievementResult {
        if (!consented) return AchievementResult.Failed("Authorization consent is required.")
        if (!appIdPattern.matches(appId) || !questIdPattern.matches(questId) || target <= 0) {
            return AchievementResult.Failed("Invalid activity quest details.")
        }
        val snapshot = discord.oauthSnapshot(appId)
        if (!snapshot.ok) {
            return AchievementResult.Failed(snapshot.message.ifBlank { "Could not read existing authorizations." })
        }
        val keepIds = snapshot.ids.toSet()
        var error: String? = null
        var startedOk = false
        var revoked = 0
        var cleanupWarning: String? = null
        try {
            val started = discord.oauthStart(appId)
            if (!started.ok || started.code.isBlank() || started.ticket.isBlank()) {
                error = started.message.ifBlank { "Could not start activity authorization." }
            } else {
                startedOk = true
                val auth = discordsays.authorize(appId, questId, started.code, started.ticket)
                val dsToken = auth.getOrNull()
                if (dsToken == null) {
                    error = auth.exceptionOrNull()?.message ?: "Activity authorization failed."
                } else {
                    discordsays.submitProgress(appId, questId, dsToken, started.ticket, target)
                        .onFailure { error = it.message ?: "Could not submit activity progress." }
                }
            }
        } finally {
            val cleanup = withContext(NonCancellable) {
                runCatching { withTimeoutOrNull(REVOKE_TIMEOUT_MS) { discord.oauthRevoke(appId, keepIds) } }.getOrNull()
            }
            if (cleanup == null || !cleanup.ok || (startedOk && cleanup.revoked == 0)) {
                cleanupWarning = cleanup?.message?.ifBlank { MANUAL_REVOKE } ?: MANUAL_REVOKE
            }
            revoked = cleanup?.revoked ?: 0
        }
        return if (error == null) {
            AchievementResult.Completed(revoked = revoked, cleanupWarning = cleanupWarning)
        } else {
            AchievementResult.Failed(reason = error!!, cleanupWarning = cleanupWarning)
        }
    }

    companion object {
        private val appIdPattern = Regex("^\\d{17,20}$")
        private val questIdPattern = Regex("^\\d{1,24}$")
        private const val REVOKE_TIMEOUT_MS = 60_000L
        private const val MANUAL_REVOKE = "Revoke this app manually in Discord Settings > Authorized Apps."
    }
}
