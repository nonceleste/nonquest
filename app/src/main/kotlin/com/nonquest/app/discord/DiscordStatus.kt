package com.nonquest.app.discord

import kotlinx.serialization.Serializable

/** What Discord shows on the profile. Times are in milliseconds, and an empty text or a zero leaves that part out. */
@Serializable
data class DiscordStatus(
    val applicationId: String,
    val type: Int,
    val name: String,
    val details: String = "",
    val state: String = "",
    val start: Long = 0,
    val end: Long = 0,
    val image: String = "",
    val imageText: String = "",
    val buttons: List<StatusButton> = emptyList()
)

@Serializable
data class StatusButton(val label: String, val url: String)
