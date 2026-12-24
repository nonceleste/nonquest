package com.nonquest.app.update

import com.nonquest.app.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val REPO = "nonceleste/nonquest"
const val REPO_URL = "https://github.com/$REPO"

@Serializable
data class Asset(val id: Long, val name: String, val size: Long, val digest: String? = null)

@Serializable
data class Release(
    @SerialName("tag_name") val tag: String,
    val name: String? = null,
    val body: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    val draft: Boolean = false,
    val assets: List<Asset> = emptyList()
) {
    val title: String get() = name?.ifBlank { null } ?: tag
    val apk: Asset? get() = assets.singleOrNull { it.name.endsWith(".apk", ignoreCase = true) }
}

private val json = Json { ignoreUnknownKeys = true }

/** The newest release that carries exactly one APK. GitHub's own order is by date text, so versions are compared here. */
fun newestRelease(body: String): Release? =
    json.decodeFromString<List<Release>>(body)
        .filter { !it.draft && it.apk != null }
        .reduceOrNull { best, next -> if (isNewerVersion(next.tag, best.tag)) next else best }

/** The first lines of the notes, without Markdown marks. */
fun Release.highlights(): List<String> = body.orEmpty().lines()
    .map { it.trim() }
    .filter { it.isNotBlank() && !it.startsWith("#") }
    .map { it.removePrefix("- ").removePrefix("* ").replace("**", "").replace("`", "").trim() }
    .filter { it.isNotBlank() }
    .take(8)

fun releaseProblem(status: Int): String = when (status) {
    403, 429 -> tr("GitHub is busy. Try again in an hour.")
    else -> tr("GitHub answered with code %s.", status)
}

fun isNewerVersion(remote: String, current: String): Boolean {
    val next = Version.parse(remote)
    val now = Version.parse(current)
    for (i in 0 until maxOf(next.numbers.size, now.numbers.size)) {
        val difference = next.numbers.getOrElse(i) { 0 }.compareTo(now.numbers.getOrElse(i) { 0 })
        if (difference != 0) return difference > 0
    }
    if (next.preview == null || now.preview == null) return next.preview == null && now.preview != null
    return comparePreviews(next.preview, now.preview) > 0
}

private class Version(val numbers: List<Int>, val preview: String?) {
    companion object {
        fun parse(raw: String): Version {
            val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore('+')
            return Version(
                clean.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 },
                clean.substringAfter('-', "").ifBlank { null }
            )
        }
    }
}

private fun comparePreviews(a: String, b: String): Int {
    val left = a.split('.')
    val right = b.split('.')
    for (i in 0 until maxOf(left.size, right.size)) {
        val x = left.getOrNull(i) ?: return -1
        val y = right.getOrNull(i) ?: return 1
        val m = x.toIntOrNull()
        val n = y.toIntOrNull()
        val difference = when {
            m != null && n != null -> m.compareTo(n)
            m != null -> -1
            n != null -> 1
            else -> x.compareTo(y)
        }
        if (difference != 0) return difference
    }
    return 0
}
