package com.nonquest.app.queue

import com.nonquest.app.quests.ActivityDesk
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.QuestFilter
import com.nonquest.app.quests.QuestSort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the quest screens can do. Selection lives here so the Quests tab and the panel over Discord share it. */
class QuestDesk(val queue: QuestQueue, val activities: ActivityDesk) {
    private val _selected = MutableStateFlow(emptySet<String>())
    val selected: StateFlow<Set<String>> = _selected.asStateFlow()

    val sort = MutableStateFlow(QuestSort.SUGGESTED)
    val filter = MutableStateFlow(QuestFilter())

    fun toggle(quest: Quest) {
        if (!quest.canRun || queue.state.value.holds(quest.id)) return
        _selected.value = if (quest.id in _selected.value) _selected.value - quest.id else _selected.value + quest.id
    }

    fun select(quests: List<Quest>) {
        _selected.value = quests.filter { it.canRun && !queue.state.value.holds(it.id) }.map { it.id }.toSet()
    }

    fun clear() {
        _selected.value = emptySet()
    }

    fun start(quest: Quest) {
        queue.start(listOf(quest.id))
        _selected.value -= quest.id
    }

    fun start() {
        queue.start(_selected.value.toList())
        clear()
    }
}
