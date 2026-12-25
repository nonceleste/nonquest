package com.nonquest.app.status

import java.io.InputStream
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream

/** A game from Discord's list, with the Android packages it is installed as, or one from a store with the address of its [picture].
 * Without [hasLogo] Discord has only a poster, which it cuts to a square. */
@Serializable
data class Game(val id: String, val name: String, val aliases: List<String> = emptyList(), val packages: List<String> = emptyList(), val art: String = "", val picture: String = "", val xbox: List<String> = emptyList(), val hasLogo: Boolean = false) {
    val image: String get() = if (art.isBlank()) picture else "https://cdn.discordapp.com/app-icons/$id/$art.png?size=512"
}

@Serializable
private data class RawGame(
    val id: String = "",
    val name: String = "",
    val aliases: List<String> = emptyList(),
    @SerialName("icon_hash") val icon: String? = null,
    @SerialName("cover_image_hash") val cover: String? = null,
    @SerialName("third_party_skus") val stores: List<RawStore> = emptyList()
)

@Serializable
private data class RawStore(val distributor: String? = null, val id: String? = null)

private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
private val ART = Regex("\\w+")

@OptIn(ExperimentalSerializationApi::class)
fun readGames(source: InputStream): List<Game> = json.decodeFromStream<List<RawGame>>(source)
    .filter { it.name.isNotBlank() && it.id.isNotEmpty() && it.id.all(Char::isDigit) }
    .map { raw ->
        Game(
            raw.id, raw.name, raw.aliases.filter { !it.equals(raw.name, ignoreCase = true) },
            raw.stores.filter { it.distributor == "google_play" }.mapNotNull { it.id },
            raw.icon?.takeIf(ART::matches) ?: raw.cover?.takeIf(ART::matches).orEmpty(),
            xbox = raw.stores.filter { it.distributor == "xbox" }.mapNotNull { it.id }.take(5),
            hasLogo = raw.icon?.let(ART::matches) == true
        )
    }

private fun plain(text: String) = buildString(text.length) { text.forEach { if (it.isLetterOrDigit()) append(it.lowercaseChar()) else if (it !in "\u2122\u00AE\u00A9\u2019'" && isNotEmpty() && last() != ' ') append(' ') } }.trimEnd()

/** Lower is better. Null when the name does not fit. */
private fun rank(text: String, wanted: String): Int? {
    val name = plain(text)
    val joined = wanted.replace(" ", "")
    // People write GTA V and mean Grand Theft Auto V.
    val initials = if (joined.length < 3) "" else name.split(' ').joinToString("") { it.take(1) }
    return when {
        name == wanted -> 0
        initials == joined -> 1
        name.startsWith("$wanted ") -> 2
        name.startsWith(wanted) || name.replace(" ", "").startsWith(joined) || initials.startsWith(joined) -> 3
        " $wanted" in name -> 4
        wanted.length > 3 && wanted in name -> 5
        else -> null
    }
}

private const val ALIAS = 10
private const val WORDS_ONLY = 20

/** Some of Discord's other names belong to another game, so a real name always wins. */
private fun score(game: Game, wanted: String): Int? =
    rank(game.name, wanted) ?: game.aliases.mapNotNull { rank(it, wanted) }.minOrNull()?.plus(ALIAS) ?: WORDS_ONLY.takeIf { matches(game.name, wanted) }

fun searchGames(games: List<Game>, query: String, limit: Int = 60): List<Game> {
    val wanted = plain(query)
    if (wanted.isEmpty()) return emptyList()
    return games.mapNotNull { game -> score(game, wanted)?.let { it to game } }
        .sortedWith(compareBy({ it.first }, { it.second.image.isBlank() }, { it.second.name.length }, { it.second.name }))
        .take(limit).map { it.second }
}

/** The store's page is about this game, and not about one that took over its page. An edition of it, like "Harbor: Winter", is fine. */
fun isSameGame(name: String, title: String): Boolean = plain(title).let { it == plain(name) || it.startsWith(plain(name) + " ") }

/** The page whose title adds the least. "Harbor: Winter" is still Harbor, but "Harbor MAX" is another game. */
fun bestPage(name: String, pages: List<StoreGame>): StoreGame? = pages.filter { isSameGame(name, it.name) }
    .minByOrNull { page -> if (plain(page.name) == plain(name)) 0 else if (page.name.drop(name.length).trimStart().firstOrNull()?.isLetterOrDigit() == true) 2 else 1 }

/** Every word of the search is in the name. */
fun matches(name: String, query: String): Boolean {
    val words = plain(query).split(' ').filter { it.isNotEmpty() }
    val have = plain(name).split(' ')
    return words.isNotEmpty() && words.all { word -> have.any { it.startsWith(word) } }
}

/** One entry for each name, best first. A game that Discord lists without a picture gets the one from the store. */
fun withStore(known: List<Game>, store: List<Game>, query: String): List<Game> {
    val byName = store.associateBy { plain(it.name) }
    val names = known.map { plain(it.name) }.toSet()
    val all = known.map { game -> if (game.image.isBlank()) game.copy(picture = byName[plain(game.name)]?.picture.orEmpty()) else game } +
        store.distinctBy { plain(it.name) }.filter { plain(it.name) !in names }
    return searchGames(all, query, all.size)
}
