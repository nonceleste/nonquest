package com.nonquest.app.discord

import com.nonquest.app.i18n.tr
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.net.URI

const val DISCORD_ORIGIN = "https://discord.com"
const val DISCORD_HOME = "$DISCORD_ORIGIN/channels/@me"
const val DISCORD_SIGN_IN = "$DISCORD_ORIGIN/nonquest-sign-in"
const val QUEST_HOME = "$DISCORD_ORIGIN/quest-home"

/** The Discord server of nonquest. */
const val SERVER_CODE = "aBjZRuzmFA"
const val SERVER_LINK = "https://discord.gg/$SERVER_CODE"
const val SERVER_PAGE = "$DISCORD_ORIGIN/invite/$SERVER_CODE"

fun questPage(id: String): String = "$QUEST_HOME#$id"

/** The address other apps know. */
fun questUrl(id: String): String = "$DISCORD_ORIGIN/quests/$id"

/** Opens the official Discord app right at the quest. The web address may first ask which app to use, such as on phones with a cloned Discord. */
fun questDeepLink(id: String): String {
    require(id.isNotEmpty() && id.all(Char::isDigit))
    return "discord://app/quests/$id"
}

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

private fun bare(raw: String) = raw.trim()
    .replaceFirst(Regex("""^authorization:\s*""", RegexOption.IGNORE_CASE), "")
    .trim().trim('"', '\'', '`')
    .replace("""\_""", "_")
    .replace("""\-""", "-")
    .replace("""\.""", ".")

/** Null when this cannot be a token. Only these characters may go into the page's script. */
fun cleanToken(raw: String): String? = bare(raw).takeIf(TOKEN::matches)

/** Discord's computer app keeps its token locked with a key of that computer, so this form opens nothing elsewhere. */
fun isLockedToken(raw: String): Boolean = bare(raw).startsWith("dQw4w9WgXcQ:")

/** Signs in on a blank intercepted page on discord.com so Discord's unload handlers cannot overwrite storage. */
fun tokenScript(token: String): String =
    "(()=>{try{localStorage.removeItem('token');localStorage.removeItem('tokens');localStorage.removeItem('MultiAccountStore');" +
        "localStorage.setItem('token',JSON.stringify('$token'));location.replace('/channels/@me');return 'ok'}catch(e){return 'err'}})()"

fun tokenConsoleSnippet(): String {
    val missing = Json.encodeToString("nonquest: ${tr("No token found. Sign in on discord.com first.")}")
    val failed = Json.encodeToString("nonquest: ${tr("Not copied. Run this in the Console of Chrome, Edge, or Firefox.")}")
    val done = Json.encodeToString("%c nonquest %c ${tr("Token copied!")} ")
    // Avoid `||` so sending the command through Discord chat never turns part of it into a spoiler tag.
    return "(()=>{let t;window.webpackChunkdiscord_app?.push([[Symbol()],{},r=>{for(const m of Object.values(r?.c?r.c:{})){if(t)return;try{const e=m?.exports;for(const a of [e,e?.default,e?.A,e?.Ay,e?.Z,e?.ZP,e?.Bo,e?.tn]){if(typeof a?._dispatchToken==='string'&&typeof a?.getId==='function'&&typeof a?.getToken==='function'){const v=a.getToken();if(typeof v==='string'&&/^[\\w-]{18,40}\\.[\\w-]{4,12}\\.[\\w-]{20,100}\$/.test(v)){t=v;break}}}}catch{}}}]);if(!t){console.log($missing);return}const ok=()=>console.log($done,'background:#5b63ff;color:#fff;font-weight:700;padding:4px 8px;border-radius:6px 0 0 6px;font-size:12px','background:#1e2030;color:#fff;font-weight:600;padding:4px 10px;border-radius:0 6px 6px 0;font-size:12px');if(typeof copy==='function'){copy(t);ok()}else navigator.clipboard.writeText(t).then(ok,()=>console.log($failed))})()"
}
