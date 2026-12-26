package com.nonquest.app

import com.nonquest.app.accounts.Account
import com.nonquest.app.discord.PageMessage
import com.nonquest.app.quests.AchievementDiscord
import com.nonquest.app.quests.AchievementResult
import com.nonquest.app.quests.AchievementRunner
import com.nonquest.app.quests.ActivityDesk
import com.nonquest.app.quests.ActivityMemory
import com.nonquest.app.quests.ActivityStep
import com.nonquest.app.quests.DiscordsaysApi
import com.nonquest.app.quests.OpenPermission
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.QuestCategory
import com.nonquest.app.quests.category
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityDeskTest {
    private val quest = Quest("987", "Harbor", task = "ACHIEVEMENT_IN_ACTIVITY", appId = "123456789012345678", target = 5.0, enrolled = true)

    private class Discord : AchievementDiscord {
        var snapshots = 0
        var broken = false
        var silent = false
        var revoked = true
        val gate = CompletableDeferred<Unit>()
        override suspend fun oauthSnapshot(appId: String): PageMessage.OAuth {
            snapshots++
            gate.await()
            return PageMessage.OAuth(1, ok = true)
        }
        override suspend fun oauthStart(appId: String) = if (broken) error("page gone") else if (silent) PageMessage.OAuth(2) else PageMessage.OAuth(2, ok = true, code = "c", ticket = "t")
        override suspend fun oauthRevoke(appId: String, keepIds: Set<String>) = PageMessage.OAuth(3, ok = revoked, revoked = if (revoked) 1 else 0)
    }

    private object Says : DiscordsaysApi {
        override suspend fun authorize(appId: String, questId: String, code: String, ticket: String) = Result.success("s")
        override suspend fun submitProgress(appId: String, questId: String, dsToken: String, ticket: String, target: Int) = Result.success(Unit)
    }

    private class Memory(override var open: List<OpenPermission> = emptyList()) : ActivityMemory

    private val running = mutableListOf<Boolean>()
    private val memory = Memory()
    private fun TestScope.desk(discord: Discord) = ActivityDesk(AchievementRunner(discord, Says), memory, this, { Account("p1", "Main") }) { running += it }
    private val harbor = OpenPermission("p1", "Main", quest.appId, "Harbor")

    @Test
    fun nothingRunsBeforeTheUserAgrees() = runTest {
        val discord = Discord()
        val desk = desk(discord)
        desk.allow()
        desk.ask(quest)
        runCurrent()
        assertEquals(ActivityStep.Asking(quest), desk.step.value)
        desk.close()
        desk.allow()
        runCurrent()
        assertNull(desk.step.value)
        assertEquals(0, discord.snapshots)
        assertTrue(memory.open.isEmpty())
    }

    @Test
    fun runsOnceAndRemembersThePermissionMeanwhile() = runTest {
        val discord = Discord()
        val desk = desk(discord)
        desk.ask(quest)
        desk.allow()
        desk.allow()
        runCurrent()
        desk.close()
        desk.ask(quest.copy(id = "5"))
        assertEquals(ActivityStep.Running("Harbor"), desk.step.value)
        assertEquals(listOf(harbor), memory.open)
        assertEquals(ActivityStep.Leftover(harbor), desk(Discord()).step.value)
        discord.gate.complete(Unit)
        runCurrent()
        assertEquals(ActivityStep.Ended(AchievementResult.Completed(1), null), desk.step.value)
        assertEquals(1, discord.snapshots)
        assertEquals(listOf(true, false), running)
        assertTrue(memory.open.isEmpty())
    }

    @Test
    fun warnsAgainAfterARetryUntilTheUserRemovedThePermission() = runTest {
        val desk = desk(Discord().apply { revoked = false; gate.complete(Unit) })
        desk.ask(quest)
        desk.allow()
        runCurrent()
        assertEquals(harbor, (desk.step.value as ActivityStep.Ended).left)
        desk.close()

        val retry = desk(Discord().apply { gate.complete(Unit) })
        assertEquals(ActivityStep.Leftover(harbor), retry.step.value)
        retry.close()
        retry.ask(quest)
        retry.allow()
        runCurrent()
        assertEquals(harbor, (retry.step.value as ActivityStep.Ended).left)
        retry.removed(harbor)
        assertNull(retry.step.value)
        assertTrue(memory.open.isEmpty())
    }

    @Test
    fun aBrokenOrUnansweredStartMayLeaveAPermission() = runTest {
        listOf(Discord().apply { broken = true }, Discord().apply { silent = true }).forEach { discord ->
            discord.gate.complete(Unit)
            memory.open = emptyList()
            val desk = desk(discord)
            desk.ask(quest)
            desk.allow()
            runCurrent()
            assertEquals(harbor, (desk.step.value as ActivityStep.Ended).left)
        }
    }

    @Test
    fun onlyJoinedActivityQuestsRunAndNeverInTheQueue() = runTest {
        val desk = desk(Discord())
        desk.ask(quest.copy(enrolled = false))
        desk.ask(quest.copy(completed = true))
        desk.ask(quest.copy(appId = ""))
        desk.ask(quest.copy(task = "ACHIEVEMENT_IN_GAME"))
        assertNull(desk.step.value)
        assertTrue(quest.runsActivity)
        assertFalse(quest.canRun)
        assertEquals(QuestCategory.PHONE, quest.category)
        assertEquals(QuestCategory.OTHER, quest.copy(appId = "").category)
    }
}
