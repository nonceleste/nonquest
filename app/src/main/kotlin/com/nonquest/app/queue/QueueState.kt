package com.nonquest.app.queue

import com.nonquest.app.quests.Quest
import kotlinx.serialization.Serializable

enum class ItemStatus { WAITING, RUNNING, DONE, FAILED }

enum class QueuePhase { IDLE, RUNNING, PAUSED }

@Serializable
data class QueueItem(val id: String, val status: ItemStatus = ItemStatus.WAITING, val value: Double = 0.0, val reason: String? = null)

/** [resumeAt] is when Discord's join limit ends. The queue goes on by itself then, and only then. */
@Serializable
data class QueueState(val items: List<QueueItem> = emptyList(), val phase: QueuePhase = QueuePhase.IDLE, val notice: String? = null, val resumeAt: Long = 0) {
    val running: QueueItem? get() = items.find { it.status == ItemStatus.RUNNING }
    val waiting: List<QueueItem> get() = items.filter { it.status == ItemStatus.WAITING }
    val done: Int get() = items.count { it.status == ItemStatus.DONE }
    val failed: Int get() = items.count { it.status == ItemStatus.FAILED }
    val isOpen: Boolean get() = phase != QueuePhase.IDLE

    fun holds(id: String): Boolean = isOpen && items.any { it.id == id && (it.status == ItemStatus.WAITING || it.status == ItemStatus.RUNNING) }

    fun add(ids: List<String>): QueueState {
        val fresh = ids.distinct().filterNot(::holds)
        return copy(resumeAt = 0, items = items.filter { it.id !in fresh } + fresh.map { QueueItem(it) }, notice = null)
    }

    fun update(id: String, change: (QueueItem) -> QueueItem): QueueState = copy(items = items.map { if (it.id == id) change(it) else it })

    /** After a restart nothing runs by itself: the interrupted quest waits, and the user resumes. */
    fun restored(): QueueState = if (!isOpen) QueueState() else copy(
        phase = if (items.any { it.status == ItemStatus.RUNNING || it.status == ItemStatus.WAITING }) QueuePhase.PAUSED else QueuePhase.IDLE,
        items = items.map { if (it.status == ItemStatus.RUNNING) it.copy(status = ItemStatus.WAITING) else it }
    )

    /** Quests already joined come before ones Discord may still refuse, and shorter ones finish first. */
    fun next(quests: List<Quest>, enrollBlocked: Boolean): Quest? = inOrder(quests).firstOrNull { it.enrolled || !enrollBlocked }

    /** The waiting quests as they will run. */
    fun inOrder(quests: List<Quest>): List<Quest> = waiting
        .mapNotNull { item -> quests.find { it.id == item.id && !it.completed } }
        .sortedWith(compareBy({ !it.enrolled }, { it.secondsLeft }))

    fun secondsLeft(quests: List<Quest>): Double = items
        .filter { it.status == ItemStatus.WAITING || it.status == ItemStatus.RUNNING }
        .sumOf { item -> quests.find { it.id == item.id }?.let { (it.target - maxOf(it.progress, item.value)).coerceAtLeast(0.0) } ?: 0.0 }
}
