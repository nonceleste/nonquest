package com.nonquest.app.quests

/** The rewards claimed one after another in one visit. They keep their places, so a claimed one does not jump away. */
fun claimRound(before: List<String>, quests: List<Quest>, current: String, now: Long): List<String> =
    (before + quests.visibleAt(now).filter { it.readyToClaim }.map { it.id } + current).distinct()

/** The next reward that still waits, looking behind [current] first and then from the start. */
fun List<Quest>.nextToClaim(current: String): Quest? {
    val here = indexOfFirst { it.id == current }
    return (drop(here + 1) + take(here.coerceAtLeast(0))).firstOrNull { it.readyToClaim }
}
