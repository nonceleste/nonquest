package com.nonquest.app.quests

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

interface DiscordsaysApi {
    suspend fun authorize(appId: String, questId: String, code: String, ticket: String): Result<String>
    suspend fun submitProgress(appId: String, questId: String, dsToken: String, ticket: String, target: Int): Result<Unit>
}

/**
 * Native HTTPS client for discordsays.com activity quests.
 * Sets Referer directly so no local desktop relay is needed.
 * Never receives or sends the user's Discord account token.
 */
object DiscordsaysClient : DiscordsaysApi {
    private const val TIMEOUT_MS = 15_000
    private const val MAX_BYTES = 64_000
    private val appIdPattern = Regex("^\\d{17,20}$")
    private val questIdPattern = Regex("^\\d{1,24}$")
    private val controlPattern = Regex("[\\r\\n\\u0000-\\u001f]")
    private val json = Json { ignoreUnknownKeys = true }

    fun allowedUrl(appId: String, action: String): String {
        require(appIdPattern.matches(appId)) { "Invalid application id" }
        val path = when (action) {
            "authorize" -> "/.proxy/acf/authorize"
            "progress" -> "/.proxy/acf/quest/progress"
            else -> throw IllegalArgumentException("Disallowed action")
        }
        return "https://$appId.discordsays.com$path"
    }

    fun buildReferrer(appId: String, ticket: String): String {
        require(appIdPattern.matches(appId)) { "Invalid application id" }
        require(ticket.isNotBlank() && !controlPattern.containsMatchIn(ticket)) { "Invalid proxy ticket" }
        val encoded = URLEncoder.encode(ticket, Charsets.UTF_8.name())
        return "https://$appId.discordsays.com/?instance_id=example-cl-instance&platform=desktop&discord_proxy_ticket=$encoded"
    }

    override suspend fun authorize(appId: String, questId: String, code: String, ticket: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(questIdPattern.matches(questId)) { "Invalid quest id" }
                require(code.isNotBlank() && !controlPattern.containsMatchIn(code)) { "Invalid authorization code" }
                val payload = buildJsonObject { put("code", code) }.toString()
                val body = post(
                    url = allowedUrl(appId, "authorize"),
                    referrer = buildReferrer(appId, ticket),
                    questId = questId,
                    authToken = "",
                    jsonBody = payload
                )
                val token = json.parseToJsonElement(body).jsonObject["token"]?.jsonPrimitive?.contentOrNull.orEmpty()
                require(token.isNotBlank()) { "No activity token returned" }
                token
            }
        }

    override suspend fun submitProgress(appId: String, questId: String, dsToken: String, ticket: String, target: Int): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(questIdPattern.matches(questId)) { "Invalid quest id" }
                require(dsToken.isNotBlank() && !controlPattern.containsMatchIn(dsToken)) { "Invalid activity token" }
                require(target > 0) { "Invalid target" }
                val payload = buildJsonObject {
                    put("progress", target)
                    put("quest_id", questId)
                }.toString()
                post(
                    url = allowedUrl(appId, "progress"),
                    referrer = buildReferrer(appId, ticket),
                    questId = questId,
                    authToken = dsToken,
                    jsonBody = payload
                )
                Unit
            }
        }

    private fun post(url: String, referrer: String, questId: String, authToken: String, jsonBody: String): String {
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Referer", referrer)
            setRequestProperty("X-Discord-Quest-ID", questId)
            setRequestProperty("X-Auth-Token", authToken)
        }
        try {
            connection.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val out = ByteArrayOutputStream()
            if (stream != null) {
                val buf = ByteArray(4096)
                stream.use { input ->
                    while (true) {
                        if (System.currentTimeMillis() > deadline) error("Response timed out")
                        val read = input.read(buf)
                        if (read <= 0) break
                        if (out.size() + read > MAX_BYTES) error("Response too large")
                        out.write(buf, 0, read)
                    }
                }
            }
            val text = out.toString(Charsets.UTF_8.name())
            require(status in 200..299) { "Activity server returned HTTP $status" }
            return text
        } finally {
            connection.disconnect()
        }
    }
}
