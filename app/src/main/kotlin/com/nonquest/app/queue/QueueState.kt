package com.nonquest.app.queue

import com.nonquest.app.quests.Quest
import kotlinx.serialization.Serializable

enum class ItemStatus { WAITING, JOINING, RUNNING, DONE, FAILED }

enum class QueuePhase { IDLE, RUNNING, PAUSED }

/** [speed] is what a running video really runs at, which is 1 when Discord [slowed] it. */
@Serializable
data class QueueItem(val id: String, val status: ItemStatus = ItemStatus.WAITING, val value: Double = 0.0, val reason: String? = null, val speed: Int = 1, val slowed: Boolean = false)

/** [resumeAt] is when Discord's join limit ends. The queue goes on by itself then, and only then. */
@Serializable
data class QueueState(val items: List<QueueItem> = emptyList(), val phase: QueuePhase = QueuePhase.IDLE, val notice: String? = null, val resumeAt: Long = 0, val userId: String = "") {
    val running: QueueItem? get() = items.find { it.status == ItemStatus.RUNNING }
    val joining: QueueItem? get() = items.find { it.status == ItemStatus.JOINING }
    val waiting: List<QueueItem> get() = items.filter { it.status == ItemStatus.WAITING || it.status == ItemStatus.JOINING }
    val done: Int get() = items.count { it.status == ItemStatus.DONE }
    val failed: Int get() = items.count { it.status == ItemStatus.FAILED }
    val isOpen: Boolean get() = phase != QueuePhase.IDLE

    fun holds(id: String): Boolean = isOpen && (id == running?.id || waiting.any { it.id == id })

    fun add(ids: List<String>): QueueState {
        val fresh = ids.distinct().filterNot(::holds)
        return copy(resumeAt = 0, items = items.filter { it.id !in fresh } + fresh.map { QueueItem(it) }, notice = null)
    }

    fun update(id: String, change: (QueueItem) -> QueueItem): QueueState = copy(items = items.map { if (it.id == id) change(it) else it })

    /** After a restart nothing runs by itself: the interrupted quest waits, and the user resumes. */
    fun restored(): QueueState = if (!isOpen) QueueState() else copy(
        phase = if (running != null || waiting.isNotEmpty()) QueuePhase.PAUSED else QueuePhase.IDLE,
        items = items.map { if (it.status == ItemStatus.RUNNING || it.status == ItemStatus.JOINING) it.copy(status = ItemStatus.WAITING) else it }
    )

    /** Only a joined quest can run. Shorter ones finish first. */
    fun next(quests: List<Quest>): Quest? = inOrder(quests).firstOrNull { it.enrolled }

    /** The quests Discord still has to accept. */
    fun unjoined(quests: List<Quest>): List<Quest> = inOrder(quests).filter { !it.enrolled }

    /** Whether the queue is joining quests now, also in the short gaps between two of them. */
    fun isJoining(quests: List<Quest>, enrollBlocked: Boolean): Boolean = phase == QueuePhase.RUNNING && running == null && !enrollBlocked && unjoined(quests).isNotEmpty()

    /** How many quests of this queue are joined, and how many there are. */
    fun joined(quests: List<Quest>): Pair<Int, Int> {
        val total = items.count { it.status != ItemStatus.FAILED }
        return total - unjoined(quests).size to total
    }

    /** The waiting quests as they will run. */
    fun inOrder(quests: List<Quest>): List<Quest> = waiting
        .mapNotNull { item -> quests.find { it.id == item.id && !it.completed } }
        .sortedWith(compareBy({ !it.enrolled }, { it.secondsLeft }))

    /** Joined quests waiting behind [currentId]. */
    fun nextJoined(quests: List<Quest>, currentId: String?): List<Quest> =
        inOrder(quests).filter { it.enrolled && it.id != currentId }

    /** Count of joined quests actually shown in the Running tab. */
    fun runnableCount(quests: List<Quest>): Int {
        if (!isOpen) return 0
        val current = quests.find { it.id == running?.id } ?: next(quests) ?: return 0
        return 1 + nextJoined(quests, current.id).size
    }

    /** [speed] is the one for videos that still wait. */
    fun secondsLeft(quests: List<Quest>, speed: Int): Double = (waiting + listOfNotNull(running))
        .sumOf { item -> quests.find { it.id == item.id }?.timeLeft(if (item.status == ItemStatus.RUNNING) item.speed else speed, item.value) ?: 0.0 }
}
