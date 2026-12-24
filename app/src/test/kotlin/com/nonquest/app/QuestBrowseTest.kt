package com.nonquest.app

import com.nonquest.app.quests.CustomPick
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.QuestCategory
import com.nonquest.app.quests.QuestEntry
import com.nonquest.app.quests.QuestFilter
import com.nonquest.app.quests.QuestSort
import com.nonquest.app.quests.QuestStatus
import com.nonquest.app.quests.RewardKind
import com.nonquest.app.quests.TaskKind
import com.nonquest.app.quests.byCategory
import com.nonquest.app.quests.category
import com.nonquest.app.quests.entries
import com.nonquest.app.quests.sortedFor
import org.junit.Assert.assertEquals
import org.junit.Test

class QuestBrowseTest {
    private val quests = listOf(
        Quest("watch", "W", "Beta", task = "WATCH_VIDEO", target = 30.0, orbs = 200, rewardKinds = listOf("orbs"), expiresAt = 50, startsAt = 1),
        Quest("joined", "J", "Alpha", task = "WATCH_VIDEO", target = 30.0, enrolled = true, enrolledAt = 9, rewardKinds = listOf("decoration"), expiresAt = 90, startsAt = 3),
        Quest("play", "P", "Gamma", task = "PLAY_ON_DESKTOP", target = 900.0, orbs = 700, rewardKinds = listOf("orbs", "ingame"), expiresAt = 20, startsAt = 2),
        Quest("xbox", "X", "delta", task = "PLAY_ON_XBOX", target = 900.0),
        Quest("ready", "R", "Eta", task = "PLAY_ON_DESKTOP", target = 900.0, enrolled = true, completed = true)
    )

    private fun ids(list: List<Quest>) = list.map { it.id }

    @Test
    fun separatesWhatThePhoneCanDo() {
        val groups = quests.byCategory()
        assertEquals(listOf(QuestCategory.READY, QuestCategory.PHONE, QuestCategory.OTHER), groups.keys.toList())
        assertEquals(listOf("watch", "joined", "play"), ids(groups.getValue(QuestCategory.PHONE)))
        assertEquals(listOf("xbox"), ids(groups.getValue(QuestCategory.OTHER)))
        assertEquals(QuestCategory.OTHER, Quest("a", "A", task = "ACHIEVEMENT_IN_GAME", target = 1.0).category)
    }

    @Test
    fun filtersAcrossGroupsButAcceptsAnythingInsideOne() {
        assertEquals(5, quests.filter(QuestFilter()::accepts).size)
        assertEquals(listOf("play"), ids(quests.filter(QuestFilter(setOf(RewardKind.ORBS, RewardKind.IN_GAME), setOf(TaskKind.PLAY))::accepts)))
        assertEquals(listOf("joined"), ids(quests.filter(QuestFilter(statuses = setOf(QuestStatus.JOINED))::accepts)))
    }

    @Test
    fun aLongGroupStartsShortUntilItIsOpened() {
        val many = (1..6).map { Quest("$it", "Q$it", task = "WATCH_VIDEO", target = 30.0) }
        val short = many.entries(QuestFilter(), QuestSort.NAME, emptySet())
        assertEquals(listOf("1", "2", "3"), short.filterIsInstance<QuestEntry.Card>().map { it.quest.id })
        assertEquals(QuestEntry.More(QuestCategory.PHONE, 6, open = false), short.last())
        assertEquals(6, many.entries(QuestFilter(), QuestSort.NAME, setOf(QuestCategory.PHONE)).count { it is QuestEntry.Card })
        assertEquals(4, many.take(4).entries(QuestFilter(), QuestSort.NAME, emptySet()).count { it is QuestEntry.Card })
    }

    @Test
    fun sorts() {
        assertEquals("play", quests.sortedFor(QuestSort.REWARD).first().id)
        assertEquals(listOf("play", "watch", "joined"), ids(quests.sortedFor(QuestSort.EXPIRING)).take(3))
        assertEquals(listOf("joined", "watch", "xbox"), ids(quests.sortedFor(QuestSort.NAME)).take(3))
        assertEquals("joined", quests.sortedFor(QuestSort.JOINED).first().id)
        assertEquals("joined", quests.sortedFor(QuestSort.RECENT).first().id)
    }

    @Test
    fun customPickTakesOneStatusAndNeverWhatThePhoneCannotRun() {
        assertEquals(listOf("watch", "joined", "play"), ids(CustomPick().pick(quests)))
        assertEquals(listOf("joined"), ids(CustomPick(joined = true).pick(quests)))
        assertEquals(listOf("watch", "play"), ids(CustomPick(joined = false).pick(quests)))
        assertEquals(listOf("watch"), ids(CustomPick(limit = 1).pick(quests)))
        assertEquals(emptyList<String>(), ids(CustomPick(setOf(RewardKind.ORBS), joined = true).pick(quests)))
    }
}
