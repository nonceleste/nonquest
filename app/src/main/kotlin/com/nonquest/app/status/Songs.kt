package com.nonquest.app.status

import java.net.URLEncoder
import kotlin.math.abs
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val SPOTIFY = "com.spotify.music"

/** Discord can show Spotify by itself once the accounts are linked there. */
enum class SpotifyWay { DISCORD, NONQUEST, OFF }

/** Where a player said it was, and when it said so. Between two reports the song simply goes on. */
data class Report(val place: Long, val at: Long)

/** What a player on this phone plays. Times are in milliseconds, and [startedAt] is when the song would have begun without a pause. */
data class Song(val packageName: String, val app: String, val title: String, val artist: String, val album: String = "", val length: Long = 0, val startedAt: Long = 0, val report: Report = Report(0, 0)) {
    val track: Triple<String, String, String> get() = Triple(packageName, title, artist)
}

/** [age] is how long ago the player reported. A faster song starts later and ends earlier, so its bar still fits. */
fun Song.playedAt(speed: Float, age: Long, now: Long): Song {
    val pace = if (speed > 0) speed else 1f
    return copy(startedAt = now - age - (report.place / pace).toLong(), length = if (length in 1..MAX_LENGTH_MS) (length / pace).toLong() else 0)
}

/** A player reports its place a little differently each time. Only a real jump counts, so Discord does not get a new status every few seconds. */
fun Song.steadyAfter(before: Song?): Song = when {
    before == null || before.track != track -> this
    before.report == report -> before
    abs(before.startedAt - startedAt) >= JUMP_MS || abs(before.length - length) >= GROWTH_MS -> this
    else -> copy(startedAt = before.startedAt, length = before.length, album = before.album)
}

private const val JUMP_MS = 3_000L

/** A live stream gets longer all the time. */
private const val GROWTH_MS = 30_000L
private const val MAX_LENGTH_MS = 12 * 60 * 60 * 1000L

/** Players that do not all call themselves audio apps. */
private val PLAYERS = setOf(
    SPOTIFY, "com.google.android.apps.youtube.music", "com.soundcloud.android", "com.apple.android.music", "deezer.android.app", "com.aspiro.tidal", "com.amazon.mp3",
    "com.tencent.ibg.joox", "com.moonvideo.android.resso", "com.sec.android.app.music", "com.miui.player", "com.maxmpz.audioplayer", "com.anghami", "com.pandora.android"
)

/** Shops, chats, and video apps also offer Android a player, so that alone does not make a music app. */
fun isMusicApp(packageName: String, audioCategory: Boolean, offersPlayer: Boolean): Boolean =
    audioCategory || packageName in PLAYERS || offersPlayer && "music" in packageName.lowercase()

/** Music apps count until the user turns them off. Other apps with sound, such as browsers and video apps, count only when the user turns them on. */
fun StatusSettings.follows(packageName: String, isMusicApp: Boolean): Boolean = when {
    packageName == SPOTIFY && spotify != null -> spotify == SpotifyWay.NONQUEST
    packageName in musicOn -> true
    packageName in musicOff -> false
    else -> isMusicApp
}

fun StatusSettings.withMusicApp(packageName: String, on: Boolean): StatusSettings =
    if (on) copy(musicOn = musicOn + packageName, musicOff = musicOff - packageName) else copy(musicOn = musicOn - packageName, musicOff = musicOff + packageName)

/** The song shows with the buttons the user chose. */
fun Song.toShown(cover: String, own: GameStatus): ShownGame = ShownGame(
    GameStatus(
        kind = StatusKind.LISTENING, name = app.take(MAX_LINE_CHARS), first = title.take(MAX_LINE_CHARS), second = artist.take(MAX_LINE_CHARS), image = cover,
        buttonLabel = own.buttonLabel, buttonLink = own.buttonLink, secondLabel = own.secondLabel, secondLink = own.secondLink
    ),
    startedAt, detected = true, until = if (length > 0) startedAt + length else 0, imageText = album.take(MAX_LINE_CHARS)
)

@Serializable
private data class SongAnswer(val results: List<StoreSong> = emptyList())

@Serializable
private data class StoreSong(val trackName: String = "", val artistName: String = "", val artworkUrl100: String = "")

private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
private val BRACKETS = Regex("""\s*[(\[][^)\]]*[)\]]""")
private val CHANNEL = Regex("""\s*(- Topic|VEVO)$""", RegexOption.IGNORE_CASE)

private fun String.plain() = replace(BRACKETS, "").trim()
private fun Song.plainTitle() = title.plain().ifEmpty { title }
private fun Song.plainArtist() = artist.replace(CHANNEL, "").trim()
private fun String.letters() = lowercase().filter(Char::isLetterOrDigit)

/** Only the title and the artist leave the phone, and nothing says who listens. */
fun coverSearch(song: Song): String? = "${song.plainArtist()} ${song.plainTitle()}".trim().takeIf { song.plainTitle().isNotEmpty() && song.plainArtist().isNotEmpty() }
    ?.let { "https://itunes.apple.com/search?media=music&entity=song&limit=10&term=" + URLEncoder.encode(it, "UTF-8") }

/** Empty when no result is this very song, because a wrong cover is worse than none. */
fun readCover(answer: String, song: Song): String = try {
    // Videos often carry the artist in front of the title.
    val titles = setOf(song.plainTitle(), song.plainTitle().substringAfter(" - ")).map { it.letters() }.filter { it.isNotEmpty() }
    val artist = song.plainArtist().letters()
    json.decodeFromString<SongAnswer>(answer).results.firstOrNull { found ->
        val by = found.artistName.letters()
        found.trackName.plain().letters() in titles && artist.isNotEmpty() && by.isNotEmpty() && (artist in by || by in artist)
    }?.artworkUrl100?.replace("100x100bb", "512x512bb")?.let(::cleanLink).orEmpty()
} catch (_: SerializationException) {
    ""
}
