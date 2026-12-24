package com.nonquest.app.quests

enum class RewardKind(val key: String, val label: String) {
    ORBS("orbs", "Orbs"), DECORATION("decoration", "Decoration"), EFFECT("effect", "Profile effect"), IN_GAME("ingame", "In-game")
}

enum class TaskKind(val label: String, val tasks: Set<String>) {
    WATCH("Watch", setOf("WATCH_VIDEO", "WATCH_VIDEO_ON_MOBILE")),
    PLAY("Play", setOf("PLAY_ON_DESKTOP", "PLAY_ON_XBOX", "PLAY_ON_PLAYSTATION")),
    STREAM("Stream", setOf("STREAM_ON_DESKTOP")),
    ACTIVITY("Activity", setOf("PLAY_ACTIVITY", "ACHIEVEMENT_IN_GAME", "ACHIEVEMENT_IN_ACTIVITY"))
}

enum class QuestStatus(val label: String) { NEW("Not joined"), JOINED("Joined"), READY("Ready to claim"), CLAIMED("Claimed") }

/** The sections of the quest list, in the order they appear. */
enum class QuestCategory(val label: String) {
    READY("Ready to claim"), PHONE("Runs on this phone"), COMPUTER("Needs a computer"), OTHER("Needs a console or the game"), CLAIMED("Claimed")
}

enum class QuestSort(val label: String) {
    SUGGESTED("Suggested"), RECENT("Most recent"), EXPIRING("Expiring soon"), JOINED("Recently joined"), REWARD("Highest reward"), NAME("A to Z")
}

val Quest.kinds: Set<RewardKind> get() = RewardKind.entries.filter { it.key in rewardKinds }.toSet()
val Quest.taskKind: TaskKind? get() = TaskKind.entries.find { task in it.tasks }
val Quest.status: QuestStatus get() = when {
    claimed -> QuestStatus.CLAIMED
    readyToClaim -> QuestStatus.READY
    enrolled -> QuestStatus.JOINED
    else -> QuestStatus.NEW
}
val Quest.category: QuestCategory get() = when {
    claimed -> QuestCategory.CLAIMED
    readyToClaim -> QuestCategory.READY
    canRun -> QuestCategory.PHONE
    task == "PLAY_ON_DESKTOP" || task == "STREAM_ON_DESKTOP" -> QuestCategory.COMPUTER
    else -> QuestCategory.OTHER
}

/** An empty group means everything in that group. */
data class QuestFilter(
    val rewards: Set<RewardKind> = emptySet(),
    val tasks: Set<TaskKind> = emptySet(),
    val statuses: Set<QuestStatus> = emptySet()
) {
    val size: Int get() = rewards.size + tasks.size + statuses.size

    fun accepts(quest: Quest): Boolean =
        (rewards.isEmpty() || quest.kinds.any { it in rewards }) &&
            (tasks.isEmpty() || quest.taskKind in tasks) &&
            (statuses.isEmpty() || quest.status in statuses)
}

fun List<Quest>.sortedFor(sort: QuestSort): List<Quest> = when (sort) {
    QuestSort.SUGGESTED -> sortedWith(compareBy({ !it.enrolled }, { it.expiresAt.takeIf { at -> at > 0 } ?: Long.MAX_VALUE }))
    QuestSort.RECENT -> sortedByDescending { it.startsAt }
    QuestSort.EXPIRING -> sortedBy { it.expiresAt.takeIf { at -> at > 0 } ?: Long.MAX_VALUE }
    QuestSort.JOINED -> sortedByDescending { it.enrolledAt }
    QuestSort.REWARD -> sortedByDescending { it.orbs }
    QuestSort.NAME -> sortedBy { it.game.ifBlank { it.name }.lowercase() }
}

fun List<Quest>.byCategory(): Map<QuestCategory, List<Quest>> = groupBy { it.category }.toSortedMap()

/** Joined and not joined exclude each other, so [joined] is one choice: null takes both. */
data class CustomPick(val rewards: Set<RewardKind> = emptySet(), val joined: Boolean? = null, val limit: Int? = null) {
    fun matches(quests: List<Quest>): List<Quest> =
        quests.filter { quest -> quest.canRun && (rewards.isEmpty() || quest.kinds.any { it in rewards }) && (joined == null || quest.enrolled == joined) }

    fun pick(quests: List<Quest>): List<Quest> = matches(quests).let { all -> limit?.let(all::take) ?: all }
}
