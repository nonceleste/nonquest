package com.nonquest.app.status

import java.time.Instant
import java.time.ZoneId

/** What the clock on the status counts. */
enum class TimeKind(val label: String) {
    NONE("No time"), SINCE_ON("Since you turned it on"), PLAYED("Your own time, counting up"), LEFT("Countdown"), CLOCK("The time of day")
}

const val MAX_HOURS = 999

/** Start and end in milliseconds. Zero leaves one out. */
data class TimeSpan(val start: Long = 0, val end: Long = 0)

fun GameStatus.span(startedAt: Long, zone: ZoneId): TimeSpan {
    val own = (hours.coerceIn(0, MAX_HOURS) * 60L + minutes.coerceIn(0, 59)) * 60_000
    return when (time) {
        TimeKind.NONE -> TimeSpan()
        TimeKind.SINCE_ON -> TimeSpan(start = startedAt)
        TimeKind.PLAYED -> TimeSpan(start = startedAt - own)
        TimeKind.LEFT -> if (own == 0L) TimeSpan() else TimeSpan(end = startedAt + own)
        TimeKind.CLOCK -> TimeSpan(start = Instant.ofEpochMilli(startedAt).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli())
    }
}

/** What the clock says now, in seconds. Null when there is none. */
fun TimeSpan.seconds(now: Long): Long? = when {
    end > 0 -> ((end - now) / 1000).coerceAtLeast(0)
    start > 0 -> ((now - start) / 1000).coerceAtLeast(0)
    else -> null
}
