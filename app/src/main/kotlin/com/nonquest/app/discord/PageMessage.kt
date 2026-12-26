package com.nonquest.app.discord

import com.nonquest.app.quests.Quest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
sealed interface PageMessage {
    @Serializable
    @SerialName("session")
    data class Session(val state: String, val userId: String = "", val userName: String = "", val handle: String = "", val avatar: String = "", val decoration: String = "", val nitro: Boolean = false) : PageMessage

    @Serializable
    @SerialName("quests")
    data class Quests(
        val quests: List<Quest>,
        val orbs: Int = -1,
        val enrollBlockedUntil: Long = 0,
        val suspendedUntil: Long = 0,
        /** Null when Discord did not answer, so the last known one stays. */
        val banner: String? = null,
        val bannerColor: String = ""
    ) : PageMessage

    @Serializable
    @SerialName("error")
    data class Error(val status: Int) : PageMessage

    @Serializable
    @SerialName("reply")
    data class Reply(
        val request: Int,
        val status: Int,
        val value: Double = 0.0,
        val completed: Boolean = false,
        val retryAfter: Int = 0,
        val captcha: Boolean = false,
        val message: String = ""
    ) : PageMessage {
        val ok: Boolean get() = status in 200..299
    }

    @Serializable
    @SerialName("open_panel")
    data object OpenPanel : PageMessage

    /** Where the claim on Discord's page stands: marked, pressed, or missing. */
    @Serializable
    @SerialName("claim")
    data class Claim(val id: String, val step: String) : PageMessage

    /** Whether Discord shows the status: shown, hidden by a setting on Discord, or failed. */
    @Serializable
    @SerialName("status")
    data class Status(val state: String, val imageRefused: Boolean = false) : PageMessage

    /** Step reply for ACHIEVEMENT_IN_ACTIVITY OAuth authorize/revoke. Never carries the Discord token. */
    @Serializable
    @SerialName("oauth")
    data class OAuth(
        val request: Int,
        val ok: Boolean = false,
        val status: Int = 0,
        val ids: List<String> = emptyList(),
        val code: String = "",
        val ticket: String = "",
        val revoked: Int = 0,
        val remaining: Int = 0,
        val message: String = ""
    ) : PageMessage

    companion object {
        private const val MAX_CHARS = 1_000_000
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(raw: String?): PageMessage? {
            if (raw == null || raw.length > MAX_CHARS) return null
            return runCatching { json.decodeFromString<PageMessage>(raw) }.getOrNull()
        }
    }
}
