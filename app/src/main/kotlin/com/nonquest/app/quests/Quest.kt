package com.nonquest.app.quests

import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.i18n.tr
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

private val WATCH_TASKS = setOf("WATCH_VIDEO", "WATCH_VIDEO_ON_MOBILE")

/** Run with heartbeats. Discord may refuse them from a phone, and the queue then says so. */
val HEARTBEAT_TASKS = setOf("PLAY_ON_DESKTOP", "STREAM_ON_DESKTOP", "PLAY_ACTIVITY")

/** The main task only when a quest has no computer task. Discord answers 403 to heartbeats for these. */
private val CONSOLE_TASKS = setOf("PLAY_ON_XBOX", "PLAY_ON_PLAYSTATION")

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
    /** The wide picture at the top of a quest card. */
    val cover: String = "",
    /** Even wider, for the top of a card, with [logo] and [publisher] written over it. */
    val hero: String = "",
    val logo: String = "",
    val publisher: String = "",
    /** The avatar decoration this quest gives, on a clear background. */
    val decoration: String = "",
    val task: String = "",
    val appId: String = "",
    val target: Double = 0.0,
    val progress: Double = 0.0,
    val rewardKinds: List<String> = emptyList(),
    val startsAt: Long = 0,
    val enrolledAt: Long = 0,
    val expiresAt: Long = 0,
    val claimUntil: Long = 0,
    val claimedAt: Long = 0,
    val enrolled: Boolean = false,
    val completed: Boolean = false,
    val claimed: Boolean = false
) {
    val readyToClaim: Boolean get() = completed && !claimed
    val canRun: Boolean get() = (task in WATCH_TASKS || task in HEARTBEAT_TASKS) && target > 0 && !completed
    /** Runs through [AchievementRunner] and never through the queue. */
    val runsActivity: Boolean get() = task == "ACHIEVEMENT_IN_ACTIVITY" && appId.isNotBlank() && target > 0 && !completed
    val isVideo: Boolean get() = task in WATCH_TASKS
    val needsConsole: Boolean get() = task in CONSOLE_TASKS
    val secondsLeft: Double get() = (target - progress).coerceAtLeast(0.0)
    /** How long it still takes. Only videos can run faster than [secondsLeft] says. */
    fun timeLeft(speed: Int, done: Double = progress): Double = (target - maxOf(progress, done)).coerceAtLeast(0.0) / if (isVideo) speed.coerceAtLeast(1) else 1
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

fun formatCount(value: Int): String = "%,d".format(Locale.forLanguageTag(AppLanguage.current.code), value)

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

fun Quest.statusLine(nitro: Boolean = false, speed: Int = 1): String = when {
    claimed -> if (claimedAt > 0) tr("Claimed %s", dateLabel(claimedAt)) else tr("Claimed")
    readyToClaim -> if (claimUntil > 0) tr("Claim before %s", dateLabel(claimUntil)) else tr("Ready to claim")
    progress > 0 && target > 0 -> tr("%s of %s, %s left", elapsedLabel(progress), durationLabel(target), durationLabel(timeLeft(speed)))
    else -> goal(nitro)
}

fun Quest.endLabel(now: Long = System.currentTimeMillis()): String? {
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

/** What to do and what for, in one sentence. */
fun Quest.goal(nitro: Boolean = false): String {
    val time = durationLabel(target)
    val prize = title(nitro)
    return when (task) {
        "WATCH_VIDEO", "WATCH_VIDEO_ON_MOBILE" -> tr("Watch the video of %s for %s and get %s.", subtitle(), time, prize)
        "PLAY_ON_DESKTOP" -> tr("Play %s for %s and get %s.", subtitle(), time, prize)
        "PLAY_ON_XBOX", "PLAY_ON_PLAYSTATION" -> tr("Play %s on a console for %s and get %s.", subtitle(), time, prize)
        "STREAM_ON_DESKTOP" -> tr("Stream %s for %s and get %s.", subtitle(), time, prize)
        "PLAY_ACTIVITY" -> tr("Play the activity of %s for %s and get %s.", subtitle(), time, prize)
        "ACHIEVEMENT_IN_GAME", "ACHIEVEMENT_IN_ACTIVITY" -> tr("Reach the achievement in %s and get %s.", subtitle(), prize)
        else -> tr("Unknown task")
    }
}

fun finishedLabel(count: Int): String = if (count == 1) tr("1 quest finished") else tr("%s quests finished", count)

/** Counts only full minutes, so the time done and the time left add up. */
fun elapsedLabel(seconds: Double): String = durationLabel(if (seconds < SHORT) seconds else seconds - seconds % 60)

fun durationLabel(seconds: Double): String {
    if (seconds < SHORT && seconds != 60.0) return tr("%s sec", ceil(seconds).toInt())
    val minutes = ceil(seconds / 60).toInt()
    return when {
        minutes < 60 -> tr("%s min", minutes)
        minutes % 60 == 0 -> tr("%s h", minutes / 60)
        else -> tr("%s h %s min", minutes / 60, minutes % 60)
    }
}

/** Below this, rounding to minutes would tell a very different time. */
private const val SHORT = 120
