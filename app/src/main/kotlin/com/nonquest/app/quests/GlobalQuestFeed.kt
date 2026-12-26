package com.nonquest.app.quests

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext

object GlobalQuestFeed {
    private const val BASE_URL = "https://api.discordquest.com"
    private const val TIMEOUT_MS = 20_000
    private const val MAX_BYTES = 12_000_000
    private val allowedPaths = setOf("/api/quests", "/api/regions")

    suspend fun fetchQuests(timeoutMs: Int = TIMEOUT_MS): Result<List<GlobalQuest>> = withContext(Dispatchers.IO) {
        fetchJson("/api/quests", timeoutMs).mapCatching { body ->
            parseGlobalQuests(body) ?: error("Invalid quest catalog")
        }
    }

    suspend fun fetchRegions(timeoutMs: Int = TIMEOUT_MS): Result<Map<String, RegionRule>> = withContext(Dispatchers.IO) {
        fetchJson("/api/regions", timeoutMs).mapCatching { body ->
            parseGlobalRegions(body) ?: error("Invalid region catalog")
        }
    }

    internal suspend fun fetchJson(path: String, timeoutMs: Int = TIMEOUT_MS): Result<String> = runCatching {
        require(path in allowedPaths) { "Disallowed catalog path" }
        val budget = timeoutMs.coerceIn(1_000, TIMEOUT_MS)
        val deadline = System.currentTimeMillis() + budget
        val connection = (URL("$BASE_URL$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = budget
            readTimeout = budget
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "nonquest")
        }
        val cancelHandle = currentCoroutineContext().job.invokeOnCompletion {
            if (it != null) runCatching { connection.disconnect() }
        }
        try {
            val code = connection.responseCode
            require(code in 200..299) { "HTTP $code" }
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            connection.inputStream.use { input ->
                while (true) {
                    if (System.currentTimeMillis() > deadline) error("Catalog timed out")
                    val read = input.read(buf)
                    if (read <= 0) break
                    if (out.size() + read > MAX_BYTES) error("Catalog too large")
                    out.write(buf, 0, read)
                }
            }
            out.toString(Charsets.UTF_8.name())
        } finally {
            cancelHandle.dispose()
            connection.disconnect()
        }
    }
}
