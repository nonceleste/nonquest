package com.nonquest.app.quests

import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.i18n.tr
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

/** Discord only counts play time reported by its own desktop app, so watching is what a phone can do. */
private val WATCH_TASKS = setOf("WATCH_VIDEO", "WATCH_VIDEO_ON_MOBILE")

@Serializable
data class Quest(
    val id: String,
    val name: String,
    val game: String = "",
    val reward: String = "",
    val rewardImage: String = "",
    val orbs: Int = 0,
    val premiumOrbs: Int = 0,
    val image: String = "",
    val task: String = "",
    val target: Double = 0.0,
    val progress: Double = 0.0,
    val rewardKinds: List<String> = emptyList(),
    val startsAt: Long = 0,
    val enrolledAt: Long = 0,
    val expiresAt: Long = 0,
    val claimUntil: Long = 0,
    val claimedAt: Long = 0,
    /** The play time counts on a console too. */
    val console: Boolean = false,
    val enrolled: Boolean = false,
    val completed: Boolean = false,
    val claimed: Boolean = false
) {
    val readyToClaim: Boolean get() = completed && !claimed
    val canRun: Boolean get() = task in WATCH_TASKS && target > 0 && !completed
    val secondsLeft: Double get() = (target - progress).coerceAtLeast(0.0)
    val inProgress: Boolean get() = enrolled && !completed
    val fraction: Float get() = if (completed) 1f else if (target > 0) (progress / target).toFloat().coerceIn(0f, 1f) else 0f
}

fun List<Quest>.visibleAt(now: Long): List<Quest> =
    filter { quest -> (if (quest.readyToClaim) quest.claimUntil else quest.expiresAt).let { it == 0L || it > now } }
        .sortedWith(compareBy({ !it.readyToClaim }, { it.claimed }, { !it.enrolled }, { it.expiresAt }))

fun List<Quest>.matching(query: String): List<Quest> =
    if (query.isBlank()) this
    else filter { quest -> listOf(quest.name, quest.game, quest.title(), if (quest.orbs > 0) "${quest.orbs} Orbs" else "").any { it.contains(query.trim(), ignoreCase = true) } }

fun Quest.orbsFor(nitro: Boolean): Int = if (nitro && premiumOrbs > orbs) premiumOrbs else orbs

fun Quest.title(nitro: Boolean = false): String = if (orbs > 0) tr("%s Orbs", formatCount(orbsFor(nitro))) else reward

fun formatCount(value: Int): String = "%,d".format(Locale.ENGLISH, value)

/** How much more Orbs a Nitro member gets, such as 1.2x. Null when the quest has no such bonus. */
fun Quest.nitroBonus(): String? {
    if (orbs <= 0 || premiumOrbs <= orbs) return null
    return "%.2f".format(Locale.ENGLISH, premiumOrbs.toDouble() / orbs).trimEnd('0').trimEnd('.') + "x"
}

/** Many ads put a slogan where the name of the game belongs, so the quest's own name comes first. */
fun Quest.subtitle(): String = when {
    game.isBlank() || name.contains(game, ignoreCase = true) -> name
    game.contains(name, ignoreCase = true) -> game
    else -> "$name ($game)"
}

fun Quest.statusLine(now: Long = System.currentTimeMillis()): String = when {
    claimed -> if (claimedAt > 0) tr("Claimed %s", dateLabel(claimedAt)) else tr("Claimed")
    readyToClaim -> if (claimUntil > 0) tr("Claim before %s", dateLabel(claimUntil)) else tr("Ready to claim")
    else -> listOfNotNull(if (enrolled) tr("%s, joined", taskLabel()) else taskLabel(), endLabel(now)).joinToString(", ")
}

private fun Quest.endLabel(now: Long): String? {
    val minutes = (expiresAt - now) / 60_000
    return when {
        expiresAt == 0L || minutes < 0 -> null
        minutes < 60 -> tr("ends in %s min", minutes + 1)
        minutes < 48 * 60 -> tr("ends in %s h", minutes / 60)
        else -> tr("ends %s", dateLabel(expiresAt))
    }
}

fun dateLabel(millis: Long): String =
    DateTimeFormatter.ofPattern("d\u00a0MMM", Locale.forLanguageTag(AppLanguage.current.code)).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

fun Quest.taskLabel(): String {
    val label = when (task) {
        "WATCH_VIDEO", "WATCH_VIDEO_ON_MOBILE" -> tr("Watch")
        "PLAY_ON_DESKTOP" -> if (console) tr("Play on PC or console") else tr("Play on a computer")
        "PLAY_ACTIVITY" -> tr("Activity")
        "STREAM_ON_DESKTOP" -> tr("Stream on a computer")
        "PLAY_ON_XBOX", "PLAY_ON_PLAYSTATION" -> tr("Play on a console")
        "ACHIEVEMENT_IN_GAME", "ACHIEVEMENT_IN_ACTIVITY" -> return tr("Achievement in the game")
        else -> return tr("Unknown task")
    }
    return when {
        target <= 0 -> label
        progress > 0 && !completed -> "$label, ${tr("%s of %s", durationLabel(progress), durationLabel(target))}"
        else -> "$label, ${durationLabel(target)}"
    }
}

fun durationLabel(seconds: Double): String =
    if (seconds < 60) tr("%s sec", ceil(seconds).toInt()) else tr("%s min", ceil(seconds / 60).toInt())
