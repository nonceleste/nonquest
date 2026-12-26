package com.nonquest.app.status

import com.nonquest.app.discord.DiscordStatus
import com.nonquest.app.discord.StatusButton
import com.nonquest.app.update.REPO_URL
import java.net.URI
import java.time.ZoneId
import kotlinx.serialization.Serializable

const val MAX_LINE_CHARS = 128
const val MAX_LABEL_CHARS = 32
const val MAX_LINK_CHARS = 256

/** [code] is Discord's own number for the kind of activity. */
enum class StatusKind(val code: Int, val label: String) {
    PLAYING(0, "Playing"), LISTENING(2, "Listening"), WATCHING(3, "Watching"), COMPETING(5, "Competing")
}

/** What can show. The user puts them in order, and the first one that has something wins. */
enum class StatusSource { GAME, MUSIC, QUEST }

/** One per profile. [accepted] means that the user read about the risk for this account. */
@Serializable
data class StatusSettings(
    val enabled: Boolean = false,
    val accepted: Boolean = false,
    val detectGames: Boolean = false,
    val detectMusic: Boolean = false,
    /** Apps the user turned on or off by hand. The others follow what kind of app they are. */
    val musicOn: Set<String> = emptySet(),
    val musicOff: Set<String> = emptySet(),
    /** Null until the user chose. */
    val spotify: SpotifyWay? = null,
    /** Off hides both the open game and the one the user filled in. */
    val showGame: Boolean = true,
    val order: List<StatusSource> = StatusSource.entries,
    /** Whether nonquest itself shows while quests run. Null until the user was asked. */
    val promote: Boolean? = null,
    /** The Discord account that agreed. */
    val userId: String = "",
    val game: GameStatus = GameStatus()
) {
    val isComplete: Boolean get() = showGame && game.name.isNotBlank()
    val followsGames: Boolean get() = showGame && detectGames

    /** A saved order may miss a source that came with a later version. */
    val ranking: List<StatusSource> get() = (order + StatusSource.entries).distinct()

    /** Another account did not agree to anything yet. */
    fun boundTo(user: String): StatusSettings = when (userId) {
        user -> this
        "" -> copy(userId = user)
        else -> copy(enabled = false, accepted = false, promote = null, userId = user)
    }

    /** The game the user filled in is always there, so it counts against quests only by its place in the order. */
    fun showsNonquest(questsRun: Boolean): Boolean =
        questsRun && accepted && promote == true && !(enabled && isComplete && ranking.indexOf(StatusSource.GAME) < ranking.indexOf(StatusSource.QUEST))

    /** The first source that has something. The game the user filled in waits behind all of them. */
    fun choose(playing: ShownGame?, heard: ShownGame?, questsSince: Long?, since: Long): ShownGame = ranking.firstNotNullOfOrNull { source ->
        when (source) {
            StatusSource.GAME -> playing
            StatusSource.MUSIC -> heard
            StatusSource.QUEST -> questsSince?.takeIf { showsNonquest(true) }?.let { ShownGame(NONQUEST_STATUS, it) }
        }?.copy(source = source)
    } ?: ShownGame(if (showGame) game else GameStatus(), since)
}

@Serializable
data class GameStatus(
    val kind: StatusKind = StatusKind.PLAYING,
    val name: String = "",
    val first: String = "",
    val second: String = "",
    val image: String = "",
    val time: TimeKind = TimeKind.SINCE_ON,
    val hours: Int = 0,
    val minutes: Int = 0,
    val buttonLabel: String = "",
    val buttonLink: String = "",
    val secondLabel: String = "",
    val secondLink: String = ""
) {
    val ownButtons: List<StatusButton> get() = listOfNotNull(buttonOf(buttonLabel, buttonLink), buttonOf(secondLabel, secondLink))

    /** A place the user leaves free holds the button to nonquest. */
    val buttons: List<StatusButton> get() = (ownButtons + NONQUEST_BUTTON).take(MAX_BUTTONS)

    /** Null removes the button, and the next one moves up. */
    fun withButton(index: Int, button: StatusButton?): GameStatus {
        val next = ownButtons.filterIndexed { at, _ -> at != index }.toMutableList()
        if (button != null) next.add(index.coerceAtMost(next.size), button)
        val (first, second) = List(MAX_BUTTONS) { next.getOrNull(it) }
        return copy(buttonLabel = first?.label.orEmpty(), buttonLink = first?.url.orEmpty(), secondLabel = second?.label.orEmpty(), secondLink = second?.url.orEmpty())
    }
}

/** Discord shows no more. */
const val MAX_BUTTONS = 2

val NONQUEST_BUTTON = StatusButton("Get nonquest", REPO_URL)

/** What others see while quests run. Discord fetches the logo itself, so it needs a public address. */
val NONQUEST_STATUS = GameStatus(name = "nonquest", first = "Discord quests on Android", image = "https://raw.githubusercontent.com/nonceleste/nonquest/main/design/brand/nonquest-icon-1024.png")

/** Discord takes a button only with both parts. */
private fun buttonOf(label: String, link: String): StatusButton? = cleanLink(link)?.takeIf { label.isNotBlank() }?.let { StatusButton(label.trim(), it) }

fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(from)) }

/** Where a row lands that was moved by [offset]. It takes a place once it covers half of the row there. */
fun dropIndex(heights: List<Int>, from: Int, offset: Float): Int {
    var place = from
    var left = kotlin.math.abs(offset)
    val step = if (offset > 0) 1 else -1
    while (place + step in heights.indices && left > heights[place + step] / 2f) {
        place += step
        left -= heights[place]
    }
    return place
}

private val APPLICATION_ID = Regex("\\d{17,20}")

fun isApplicationId(raw: String): Boolean = APPLICATION_ID.matches(raw)

/** Null when this is not a public web address. Discord fetches pictures and opens links from there. */
fun cleanLink(raw: String): String? {
    val link = raw.trim()
    val uri = runCatching { URI(link) }.getOrNull() ?: return null
    return link.takeIf { it.length <= MAX_LINK_CHARS && uri.scheme == "https" && uri.host?.contains('.') == true && uri.userInfo == null }
}

/** What shows now: the open game, the song that plays, or else what the user filled in. A song ends at [until]. */
data class ShownGame(val game: GameStatus, val startedAt: Long, val detected: Boolean = false, val until: Long = 0, val imageText: String = "", val source: StatusSource? = null)

/** The open game shows with the buttons the user chose. */
fun PhoneGame.toStatus(own: GameStatus): GameStatus =
    GameStatus(name = name.take(MAX_LINE_CHARS), image = image, buttonLabel = own.buttonLabel, buttonLink = own.buttonLink, secondLabel = own.secondLabel, secondLink = own.secondLink)

/** Null while something that Discord needs is missing. */
fun ShownGame.toDiscord(applicationId: String, zone: ZoneId = ZoneId.systemDefault()): DiscordStatus? {
    if (!isApplicationId(applicationId) || game.name.isBlank()) return null
    val span = if (until > 0) TimeSpan(startedAt, until) else game.span(startedAt, zone)
    return DiscordStatus(
        applicationId = applicationId,
        type = game.kind.code,
        name = game.name.trim(),
        details = game.first.trim(),
        state = game.second.trim(),
        start = span.start,
        end = span.end,
        image = cleanLink(game.image).orEmpty(),
        imageText = imageText,
        buttons = game.buttons
    )
}
