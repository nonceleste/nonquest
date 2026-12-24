package com.nonquest.app.discord

import java.net.URI

const val DISCORD_ORIGIN = "https://discord.com"
const val DISCORD_HOME = "$DISCORD_ORIGIN/channels/@me"
const val QUEST_HOME = "$DISCORD_ORIGIN/quest-home"

fun questPage(id: String): String = "$QUEST_HOME#$id"

/** The address other apps know. */
fun questUrl(id: String): String = "$DISCORD_ORIGIN/quests/$id"

fun isDiscordPage(url: String?): Boolean {
    val uri = runCatching { URI(url.orEmpty()) }.getOrNull() ?: return false
    return uri.scheme == "https" && uri.host == "discord.com" && uri.userInfo == null && uri.port in setOf(-1, 443)
}

fun desktopSiteAgent(defaultAgent: String): String {
    val chrome = Regex("""Chrome/([\d.]+)""").find(defaultAgent)?.groupValues?.get(1) ?: return defaultAgent
    return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chrome Safari/537.36"
}
