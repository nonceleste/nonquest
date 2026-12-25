package com.nonquest.app.status

import java.net.URLEncoder
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The name and picture of a game as its store shows them. */
@Serializable
data class StoreGame(val name: String, val image: String)

@Serializable
private data class AppStoreAnswer(val results: List<AppStoreGame> = emptyList())

@Serializable
private data class AppStoreGame(val trackId: Long = 0, val trackName: String = "", val primaryGenreId: Int = 0, val artworkUrl512: String = "")

private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
private const val GAMES_GENRE = 6014
private val PLAY_TITLE = Regex("""<meta property="og:title" content="([^"]*)"""")
private val PLAY_IMAGE = Regex("""<meta property="og:image" content="(https://play-lh\.googleusercontent\.com/[\w/-]+)[^"]*"""")
private val PACKAGE = Regex("[A-Za-z0-9_.]+")

/** Google Play knows an installed game by its package, so this is always the same game and not one with a similar name. */
fun playPage(packageName: String): String? = packageName.takeIf(PACKAGE::matches)?.let { "https://play.google.com/store/apps/details?hl=en&id=$it" }

fun readPlayPage(page: String): StoreGame? {
    val name = PLAY_TITLE.find(page)?.groupValues?.get(1)?.removeSuffix(" - Apps on Google Play")?.unescaped()?.trim().orEmpty()
    val image = PLAY_IMAGE.find(page)?.groupValues?.get(1) ?: return null
    return if (name.isEmpty()) null else StoreGame(name, "$image=s512")
}

private fun String.unescaped() = replace("&#39;", "'").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

fun appStoreSearch(query: String, country: String): String =
    "https://itunes.apple.com/search?media=software&entity=software&limit=50&country=${country.lowercase().takeIf { Regex("[a-z]{2}").matches(it) } ?: "us"}&term=" + URLEncoder.encode(query, "UTF-8")

/** The store also answers with other apps and with games that only are similar. Both are left out. */
fun readAppStore(answer: String, query: String): List<Game> = try {
    json.decodeFromString<AppStoreAnswer>(answer).results
        .filter { it.primaryGenreId == GAMES_GENRE && it.trackId > 0 && matches(it.trackName, query) }
        .map { Game("ios-${it.trackId}", it.trackName.trim(), picture = cleanLink(it.artworkUrl512).orEmpty()) }
} catch (_: SerializationException) {
    emptyList()
}

@Serializable
private data class XboxAnswer(@SerialName("Products") val products: List<XboxProduct> = emptyList())

@Serializable
private data class XboxProduct(@SerialName("LocalizedProperties") val texts: List<XboxText> = emptyList())

@Serializable
private data class XboxText(@SerialName("ProductTitle") val title: String = "", @SerialName("Images") val images: List<XboxImage> = emptyList())

@Serializable
private data class XboxImage(@SerialName("ImagePurpose") val purpose: String = "", @SerialName("Width") val width: Int = 0, @SerialName("Height") val height: Int = 0, @SerialName("Uri") val uri: String = "")

private val PRODUCT = Regex("[A-Za-z0-9]{12}")

fun xboxPage(products: List<String>): String? =
    products.filter(PRODUCT::matches).takeIf { it.isNotEmpty() }?.let { "https://displaycatalog.mp.microsoft.com/v7.0/products?bigIds=${it.joinToString(",")}&market=US&languages=en-us" }

/** The square box art, which shows the whole title. */
fun readXbox(answer: String): List<StoreGame> = try {
    json.decodeFromString<XboxAnswer>(answer).products.mapNotNull { it.texts.firstOrNull() }.mapNotNull { text ->
        text.images.firstOrNull { it.purpose == "BoxArt" && it.width == it.height && it.uri.startsWith("//store-images.s-microsoft.com/") }
            ?.let { StoreGame(text.title, "https:${it.uri}?w=512&h=512") }
    }
} catch (_: SerializationException) {
    emptyList()
}
