package com.nonquest.app.status

/** An app came to the front, or null when the screen went off. */
data class AppEvent(val time: Long, val packageName: String?)

/** A game that was opened at [since]. [leftAt] is set while something else is in front. */
data class Play(val packageName: String, val since: Long, val leftAt: Long? = null)

const val AWAY_MS = 120_000L

/** A short look at a message is still the same round, so its time goes on. */
fun Play?.after(event: AppEvent, isGame: (String) -> Boolean): Play? {
    val name = event.packageName
    return when {
        name == null || !isGame(name) -> if (this == null || leftAt != null) this else copy(leftAt = event.time)
        this?.packageName == name && isOn(event.time) -> copy(leftAt = null)
        else -> Play(name, event.time)
    }
}

fun Play.isOn(now: Long): Boolean = leftAt == null || now - leftAt <= AWAY_MS
