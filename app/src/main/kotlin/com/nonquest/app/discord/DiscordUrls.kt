package com.nonquest.app.discord

import org.json.JSONObject
import java.net.URI

const val DISCORD_ORIGIN = "https://discord.com"
const val DISCORD_HOME = "$DISCORD_ORIGIN/channels/@me"
const val DISCORD_LOGIN = "$DISCORD_ORIGIN/login"
const val QUEST_HOME = "$DISCORD_ORIGIN/quest-home"

fun questPage(id: String): String = "$QUEST_HOME#$id"

/** The address other apps know. */
fun questUrl(id: String): String = "$DISCORD_ORIGIN/quests/$id"

fun isDiscordPage(url: String?): Boolean {
    val uri = runCatching { URI(url.orEmpty()) }.getOrNull() ?: return false
    return uri.scheme == "https" && uri.host == "discord.com" && uri.userInfo == null && uri.port in setOf(-1, 443)
}

// Discord counts play quests from its desktop app only, and knows the app by this request header.
const val DISCORD_APP_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) discord/1.0.9031 Chrome/132.0.6834.110 Electron/33.1.0 Safari/537.36"

/** Keeps the page itself a browser, so it does not look for the parts of the desktop app. */
fun pageAgentScript(agent: String): String =
    "Object.defineProperty(Navigator.prototype,'userAgent',{configurable:true,get:()=>${JSONObject.quote(agent)}});"

fun desktopSiteAgent(defaultAgent: String): String {
    val chrome = Regex("""Chrome/([\d.]+)""").find(defaultAgent)?.groupValues?.get(1) ?: return defaultAgent
    return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chrome Safari/537.36"
}

private val TOKEN = Regex("""[\w-]{18,40}\.[\w-]{4,12}\.[\w-]{20,100}""")

private fun bare(raw: String) = raw.trim().trim('"')

/** Null when this cannot be a token. Only these characters may go into the page's script. */
fun cleanToken(raw: String): String? = bare(raw).takeIf(TOKEN::matches)

/** Discord's computer app keeps its token locked with a key of that computer, so this form opens nothing elsewhere. */
fun isLockedToken(raw: String): Boolean = bare(raw).startsWith("dQw4w9WgXcQ:")

/** Signs in the way Discord's page remembers a login. The page removes its own way to the storage, and a frame still has it. */
fun tokenScript(token: String): String =
    "(()=>{const frame=document.createElement('iframe');document.body.append(frame);" +
        "frame.contentWindow.localStorage.setItem('token',JSON.stringify('$token'));frame.remove();location.replace('/channels/@me')})()"
