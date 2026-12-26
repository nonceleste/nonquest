package com.nonquest.app

import com.nonquest.app.discord.PageMessage.Reply
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState
import com.nonquest.app.queue.QueueItem
import com.nonquest.app.queue.ItemStatus
import com.nonquest.app.queue.QuestApi
import com.nonquest.app.queue.QuestQueue
import com.nonquest.app.queue.QueuePhase
import com.nonquest.app.queue.QueueState
import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.queue.countdownHeadline
import com.nonquest.app.quests.Quest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuestQueueTest {
    private class FakeDiscord(private val scope: TestScope, quests: List<Quest>) : QuestApi {
        override val state = MutableStateFlow(SessionState(SessionPhase.SIGNED_IN, quests = quests))
        val calls = mutableListOf<String>()
        var enrollReply = Reply(0, 200)
        var acceptsJoins = true
        var watchReply: (Int) -> Reply? = { null }

        private fun change(id: String, block: (Quest) -> Quest) = state.update { s -> s.copy(quests = s.quests.map { if (it.id == id) block(it) else it }) }

        override suspend fun enroll(id: String): Reply {
            calls += "enroll $id"
            if (enrollReply.ok && acceptsJoins) change(id) { it.copy(enrolled = true) }
            return enrollReply
        }

        override suspend fun watch(id: String, timestamp: Int): Reply {
            calls += "watch $id $timestamp @${scope.currentTime / 1000}"
            watchReply(timestamp)?.let { return it }
            val done = timestamp >= state.value.quests.first { it.id == id }.target
            change(id) { it.copy(progress = timestamp.toDouble(), completed = done) }
            return Reply(0, 200, value = timestamp.toDouble(), completed = done)
        }

        var beatReply: (Int) -> Reply? = { null }
        private var beats = 0

        override suspend fun beat(id: String, terminal: Boolean): Reply {
            calls += "beat $id $terminal @${scope.currentTime / 1000}"
            val value = 20.0 * beats++
            beatReply(beats)?.let { return it }
            val done = value >= state.value.quests.first { it.id == id }.target
            change(id) { it.copy(progress = value, completed = done) }
            return Reply(0, 200, value = value, completed = done)
        }

        var onReload: () -> Unit = {}
        override suspend fun reload() = onReload()
    }

    private fun watch(id: String, enrolled: Boolean = true) = Quest(id, id, task = "WATCH_VIDEO", target = 12.0, enrolled = enrolled)

    private fun play(id: String) = Quest(id, id, task = "PLAY_ON_DESKTOP", target = 40.0, enrolled = true)

    private fun TestScope.queue(api: FakeDiscord, videoSpeed: () -> Int = { 1 }) = QuestQueue(api, this, { currentTime }, {}, videoSpeed).also { queue ->
        queue.enrollLimit = { until -> api.state.update { it.copy(enrollBlockedUntil = until) } }
    }

    @Test
    fun joinsEverythingFirstThenWatchesInRealTime() = runTest {
        val api = FakeDiscord(this, listOf(watch("a", enrolled = false), watch("b", enrolled = false), watch("joined").copy(target = 5.0)))
        val queue = queue(api)
        queue.start(listOf("a", "b", "joined"))
        assertNull(queue.state.value.running)
        advanceTimeBy(1_000)
        assertEquals(2 to 3, queue.state.value.joined(api.state.value.quests))
        assertNull(queue.state.value.running)
        advanceUntilIdle()
        assertEquals(
            listOf("enroll a", "enroll b", "watch joined 5 @7", "watch a 5 @12", "watch a 10 @17", "watch a 12 @19", "watch b 5 @24", "watch b 10 @29", "watch b 12 @31"),
            api.calls
        )
        assertTrue(queue.state.value.items.all { it.status == ItemStatus.DONE })
        assertEquals(QueuePhase.IDLE, queue.state.value.phase)
    }

    @Test
    fun anEnrollLimitLetsJoinedQuestsRunAndKeepsTheRestWaiting() = runTest {
        val api = FakeDiscord(this, listOf(watch("new", enrolled = false), watch("joined")))
        api.enrollReply = Reply(0, 429, retryAfter = 5000)
        val queue = queue(api)
        queue.start(listOf("new", "joined"))
        advanceUntilIdle()
        assertEquals(1, api.calls.count { it == "enroll new" })
        val items = queue.state.value.items.associate { it.id to it.status }
        assertEquals(ItemStatus.DONE, items["joined"])
        assertEquals(ItemStatus.WAITING, items["new"])
        assertEquals(QueuePhase.PAUSED, queue.state.value.phase)
        assertTrue(queue.state.value.notice!!.contains("join limit"))
        assertEquals(api.state.value.enrollBlockedUntil, queue.state.value.resumeAt)
        assertTrue(queue.state.value.resumeAt > 0)
        queue.resume()
        assertEquals(0, queue.state.value.resumeAt)
    }

    @Test
    fun pausingStopsRequestsAndResumingNeverRunsTwoLoops() = runTest {
        val api = FakeDiscord(this, listOf(watch("w").copy(target = 40.0)))
        val queue = queue(api)
        queue.start(listOf("w"))
        advanceTimeBy(11_000)
        queue.pause()
        val sent = api.calls.size
        advanceTimeBy(60_000)
        assertEquals(sent, api.calls.size)
        repeat(3) { queue.resume() }
        advanceUntilIdle()
        val stamps = api.calls.map { it.split(" ")[2].toInt() }
        assertEquals(stamps.distinct(), stamps)
        assertEquals(40, stamps.last())
    }

    @Test
    fun givesUpWithAReason() = runTest {
        val api = FakeDiscord(this, listOf(watch("w")))
        api.watchReply = { Reply(0, 400, message = "Invalid progress") }
        val queue = queue(api)
        queue.start(listOf("w"))
        advanceUntilIdle()
        assertEquals("Invalid progress", queue.state.value.items.single().reason)
        assertEquals(4, api.calls.count { it.startsWith("watch") })
    }

    @Test
    fun aLostConnectionIsWaitedOutAndNeverFailsAQuest() = runTest {
        val api = FakeDiscord(this, listOf(watch("a"), watch("b")))
        api.watchReply = { if (currentTime in 6_000L..120_000L) Reply(0, 0) else null }
        val queue = queue(api)
        queue.start(listOf("a", "b"))
        advanceUntilIdle()
        assertTrue(queue.state.value.items.all { it.status == ItemStatus.DONE })

        val dead = FakeDiscord(this, listOf(watch("a"), watch("b")))
        dead.watchReply = { Reply(0, 0) }
        val stopped = queue(dead)
        stopped.start(listOf("a", "b"))
        advanceUntilIdle()
        assertEquals(QueuePhase.PAUSED, stopped.state.value.phase)
        assertEquals(listOf("a", "b"), stopped.state.value.waiting.map { it.id })
        assertTrue(stopped.state.value.notice!!.contains("connection"))
    }

    @Test
    fun aFailedQuestCanStartAgainAndOneFinishedElsewhereIsDropped() = runTest {
        val api = FakeDiscord(this, listOf(watch("a"), watch("b")))
        api.watchReply = { Reply(0, 400, message = "Invalid progress") }
        val queue = queue(api)
        queue.start(listOf("a"))
        advanceUntilIdle()
        assertEquals(1, queue.state.value.failed)
        api.watchReply = { null }
        queue.start(listOf("a", "b"))
        api.state.update { s -> s.copy(quests = s.quests.map { if (it.id == "b") it.copy(completed = true) else it }) }
        advanceUntilIdle()
        assertEquals(listOf("a" to ItemStatus.DONE), queue.state.value.items.map { it.id to it.status })
        assertEquals(QueuePhase.IDLE, queue.state.value.phase)
    }

    @Test
    fun addingDuringARunKeepsTheRunningQuestAndItsProgress() = runTest {
        val api = FakeDiscord(this, listOf(watch("a").copy(target = 40.0), watch("b").copy(target = 60.0)))
        api.watchReply = { at -> if (at < 40) Reply(0, 200, value = at.toDouble()) else null }
        val queue = queue(api)
        queue.start(listOf("a"))
        advanceTimeBy(11_000)
        queue.start(listOf("b"))
        advanceUntilIdle()
        assertEquals(mapOf("a" to ItemStatus.DONE, "b" to ItemStatus.DONE), queue.state.value.items.associate { it.id to it.status })
        val stamps = api.calls.filter { it.startsWith("watch a") }.map { it.split(" ")[2].toInt() }
        assertEquals(listOf(5, 10, 15, 20, 25, 30, 35, 40), stamps)
    }

    @Test
    fun aRefusedSignInStopsTheQueueInsteadOfFailingEveryQuest() = runTest {
        val api = FakeDiscord(this, listOf(watch("a"), watch("b")))
        api.watchReply = { Reply(0, 401) }
        val queue = queue(api)
        queue.start(listOf("a", "b"))
        advanceUntilIdle()
        assertEquals(QuestQueue.SIGN_IN_NOTICE, queue.state.value.notice)
        assertEquals(2, queue.state.value.waiting.size)
    }

    @Test
    fun aQueueThatWaitsForTheLimitForgetsItAfterASignOutOrTheLastSkip() = runTest {
        fun limited(): QuestQueue {
            val api = FakeDiscord(this, listOf(watch("new", enrolled = false)))
            api.enrollReply = Reply(0, 429, retryAfter = 5000)
            return queue(api).also { it.start(listOf("new")) }
        }
        val signedOut = limited()
        val skipped = limited()
        val left = limited()
        advanceUntilIdle()
        assertTrue(listOf(signedOut, skipped, left).all { it.state.value.resumeAt > 0 })
        signedOut.pause(QuestQueue.SIGN_IN_NOTICE)
        assertEquals(0, signedOut.state.value.resumeAt)
        assertEquals(QuestQueue.SIGN_IN_NOTICE, signedOut.state.value.notice)
        assertEquals(1, signedOut.state.value.waiting.size)
        skipped.skip()
        assertEquals(0, skipped.state.value.resumeAt)
        left.pause()
        assertTrue(left.state.value.resumeAt > 0)
    }

    @Test
    fun signingOutPausesInsteadOfBlamingTheConnection() = runTest {
        val api = FakeDiscord(this, emptyList())
        api.state.value = SessionState(SessionPhase.SIGNED_OUT)
        val queue = queue(api).apply { restore(QueueState().add(listOf("a")).copy(phase = QueuePhase.PAUSED)); resume() }
        advanceUntilIdle()
        assertEquals(QuestQueue.SIGN_IN_NOTICE, queue.state.value.notice)
        assertEquals(1, queue.state.value.waiting.size)
    }

    @Test
    fun resumingBeforeTheListLoadsKeepsTheQueue() = runTest {
        val quest = watch("a")
        val saved = QueueState().add(listOf("a")).copy(phase = QueuePhase.PAUSED)
        val offline = FakeDiscord(this, emptyList())
        val waiting = queue(offline).apply { restore(saved); resume() }
        advanceUntilIdle()
        assertEquals(QueuePhase.PAUSED, waiting.state.value.phase)
        assertEquals(listOf("a"), waiting.state.value.waiting.map { it.id })

        val late = FakeDiscord(this, emptyList())
        late.onReload = { if (late.state.value.quests.isEmpty()) late.state.value = late.state.value.copy(quests = listOf(quest)) }
        val loaded = queue(late).apply { restore(saved); resume() }
        advanceUntilIdle()
        assertEquals(ItemStatus.DONE, loaded.state.value.items.single().status)
    }

    @Test
    fun skippingMovesOnAndUnsupportedQuestsNeverStart() = runTest {
        val api = FakeDiscord(this, listOf(watch("a").copy(target = 40.0), watch("b").copy(target = 50.0), Quest("x", "x", task = "ACHIEVEMENT_IN_GAME", target = 9.0)))
        val queue = queue(api)
        queue.start(listOf("x"))
        assertEquals(QueuePhase.IDLE, queue.state.value.phase)
        queue.start(listOf("a", "b", "b"))
        advanceTimeBy(6_000)
        queue.skip()
        advanceUntilIdle()
        assertEquals(listOf("b"), queue.state.value.items.map { it.id })
        assertNull(queue.state.value.notice)
    }

    @Test
    fun playQuestsBeatInRealTimeUntilDiscordSaysDone() = runTest {
        val api = FakeDiscord(this, listOf(play("p")))
        val queue = queue(api)
        queue.start(listOf("p"))
        advanceUntilIdle()
        assertEquals(listOf("beat p false @0", "beat p false @20", "beat p false @40"), api.calls)
        assertEquals(ItemStatus.DONE, queue.state.value.items.single().status)
    }

    @Test
    fun aRefusedHeartbeatFailsOnlyThatQuestAndIsNotRepeated() = runTest {
        val api = FakeDiscord(this, listOf(play("p"), watch("w")))
        api.beatReply = { Reply(0, 403) }
        val queue = queue(api)
        queue.start(listOf("p", "w"))
        advanceUntilIdle()
        assertEquals(1, api.calls.count { it.startsWith("beat") })
        assertEquals(1, queue.state.value.failed)
        assertEquals(1, queue.state.value.done)
        assertNull(queue.state.value.notice)
    }

    @Test
    fun aHeartbeatThatSignsOutHoldsTheQueue() = runTest {
        val api = FakeDiscord(this, listOf(play("p"), play("q")))
        api.beatReply = { Reply(0, 401) }
        val queue = queue(api)
        queue.start(listOf("p", "q"))
        advanceUntilIdle()
        assertEquals(1, api.calls.count { it.startsWith("beat") })
        assertEquals(QueuePhase.PAUSED, queue.state.value.phase)
        assertEquals(QuestQueue.SIGN_IN_NOTICE, queue.state.value.notice)
        assertEquals(1, queue.state.value.failed)
    }

    @Test
    fun aWaitingQuestCanLeaveTheQueueWhileAnotherRuns() = runTest {
        val api = FakeDiscord(this, listOf(watch("a"), watch("b")))
        val queue = queue(api)
        queue.start(listOf("a", "b"))
        testScheduler.runCurrent()
        val waiting = queue.state.value.waiting.single().id
        queue.remove(waiting)
        advanceUntilIdle()
        assertEquals(1, queue.state.value.done)
        assertEquals(false, queue.state.value.items.any { it.id == waiting })
    }

    @Test
    fun aPausedQueueNamesTheQuestItGoesOnWith() {
        val state = QueueState(listOf(QueueItem("long"), QueueItem("new"), QueueItem("short"), QueueItem("done")), QueuePhase.PAUSED)
        val quests = listOf(watch("long").copy(target = 900.0), watch("new", enrolled = false), watch("short"), watch("done").copy(completed = true))
        assertEquals(listOf("short", "long", "new"), state.inOrder(quests).map { it.id })
        assertEquals("short", state.next(quests)?.id)
        assertEquals(listOf("new"), state.unjoined(quests).map { it.id })
        assertNull(state.next(quests.filter { !it.enrolled }))
    }

    @Test
    fun aHeartbeatThatNeverCountsGivesUp() = runTest {
        val api = FakeDiscord(this, listOf(play("p")))
        api.beatReply = { Reply(0, 200) }
        val queue = queue(api)
        queue.start(listOf("p"))
        advanceUntilIdle()
        assertEquals(10, api.calls.size)
        assertTrue(api.calls.last().startsWith("beat p true"))
        assertEquals(ItemStatus.FAILED, queue.state.value.items.single().status)
    }

    @Test
    fun watchAndBeatFailFastOnCaptchaAndWatchFailsOn403() = runTest {
        val watchCaptcha = FakeDiscord(this, listOf(watch("w")))
        watchCaptcha.watchReply = { Reply(0, 400, captcha = true) }
        val q1 = queue(watchCaptcha)
        q1.start(listOf("w"))
        advanceUntilIdle()
        assertEquals(1, watchCaptcha.calls.count { it.startsWith("watch") })
        assertTrue(q1.state.value.items.single().reason!!.contains("captcha"))

        val watch403 = FakeDiscord(this, listOf(watch("w")))
        watch403.watchReply = { Reply(0, 403, message = "Forbidden") }
        val q2 = queue(watch403)
        q2.start(listOf("w"))
        advanceUntilIdle()
        assertEquals(1, watch403.calls.count { it.startsWith("watch") })
        assertEquals("Forbidden", q2.state.value.items.single().reason)

        val beatCaptcha = FakeDiscord(this, listOf(play("p")))
        beatCaptcha.beatReply = { Reply(0, 400, captcha = true) }
        val q3 = queue(beatCaptcha)
        q3.start(listOf("p"))
        advanceUntilIdle()
        assertEquals(1, beatCaptcha.calls.count { it.startsWith("beat") })
        assertTrue(q3.state.value.items.single().reason!!.contains("captcha"))
    }

    @Test
    fun aRateLimitedHeartbeatDoesNotAddAnExtraBeatDelay() = runTest {
        val api = FakeDiscord(this, listOf(play("p")))
        var first = true
        api.beatReply = {
            if (first) {
                first = false
                Reply(0, 429, retryAfter = 10)
            } else {
                Reply(0, 200, completed = true)
            }
        }
        val queue = queue(api)
        queue.start(listOf("p"))
        advanceUntilIdle()
        assertEquals(listOf("beat p false @0", "beat p false @10"), api.calls)
        assertEquals(ItemStatus.DONE, queue.state.value.items.single().status)
    }

    @Test
    fun pausingAnActiveHeartbeatClosesTheSessionWithTerminalTrue() = runTest {
        val api = FakeDiscord(this, listOf(play("p").copy(target = 900.0)))
        val queue = queue(api)
        queue.start(listOf("p"))
        advanceTimeBy(5_000)
        queue.pause()
        advanceUntilIdle()
        assertEquals(listOf("beat p false @0", "beat p true @5"), api.calls)
    }

    @Test
    fun aRestoredQueueWaitsForTheUser() {
        val saved = QueueState().add(listOf("a", "b")).copy(phase = QueuePhase.RUNNING).update("a") { it.copy(status = ItemStatus.RUNNING, value = 9.0) }
        val restored = saved.restored()
        assertEquals(QueuePhase.PAUSED, restored.phase)
        assertEquals(2, restored.waiting.size)
        assertEquals(QueueState(), QueueState(items = restored.items, phase = QueuePhase.IDLE).restored())
    }

    @Test
    fun changingDiscordAccountStopsTheQueue() = runTest {
        val api = FakeDiscord(this, listOf(watch("a").copy(target = 900.0)))
        api.state.value = api.state.value.copy(userId = "userA")
        val queue = queue(api)
        queue.start(listOf("a"))
        advanceTimeBy(15_000)
        queue.pause(QuestQueue.SIGN_IN_NOTICE)
        assertTrue(queue.state.value.isOpen)
        queue.bindUser("userB")
        assertEquals(QueueState(), queue.state.value)
    }

    @Test
    fun skippingPausedQueueRemovesTheDisplayedNextQuest() = runTest {
        val api = FakeDiscord(this, listOf(watch("long").copy(target = 900.0), watch("short").copy(target = 30.0)))
        val queue = queue(api)
        queue.restore(QueueState(listOf(QueueItem("long"), QueueItem("short")), QueuePhase.PAUSED))
        queue.skip()
        assertEquals(listOf("long"), queue.state.value.waiting.map { it.id })
    }

    @Test
    fun addingToAQueueThatWaitsForTheJoinLimitKeepsItsResumeTime() = runTest {
        val api = FakeDiscord(this, listOf(watch("long", enrolled = false), watch("short", enrolled = false)))
        val queue = queue(api)
        queue.restore(QueueState(listOf(QueueItem("long")), QueuePhase.PAUSED, notice = "wait", resumeAt = 5_000))
        queue.start(listOf("short"))
        assertEquals(listOf("long", "short"), queue.state.value.waiting.map { it.id })
        assertEquals("wait", queue.state.value.notice)
        assertEquals(5_000L, queue.state.value.resumeAt)
    }

    @Test
    fun addingToAnOpenQueueDoesNotInterruptOrUnpauseIt() = runTest {
        val api = FakeDiscord(this, listOf(watch("long").copy(target = 60.0), watch("short").copy(target = 20.0)))
        val queue = queue(api)
        queue.start(listOf("long"))
        advanceTimeBy(6_000)
        queue.start(listOf("short"))
        assertEquals("long", queue.state.value.running?.id)
        queue.pause()
        queue.start(listOf("short"))
        assertEquals(QueuePhase.PAUSED, queue.state.value.phase)
        advanceUntilIdle()
        assertEquals(QueuePhase.PAUSED, queue.state.value.phase)
    }

    @Test
    fun aJoinedQuestStartsAtOnceWhileOthersWaitForTheLimit() = runTest {
        val api = FakeDiscord(this, listOf(watch("new", enrolled = false), watch("joined")))
        api.enrollReply = Reply(0, 429, retryAfter = 5000)
        val queue = queue(api)
        queue.start(listOf("new"))
        advanceUntilIdle()
        val resumeAt = queue.state.value.resumeAt
        queue.start(listOf("joined"))
        advanceUntilIdle()
        assertEquals(1, queue.state.value.done)
        assertEquals(1, api.calls.count { it == "enroll new" })
        assertEquals(QueuePhase.PAUSED, queue.state.value.phase)
        assertEquals(resumeAt, queue.state.value.resumeAt)
    }

    @Test
    fun cancellingTheJoiningKeepsTheJoinedQuests() = runTest {
        val api = FakeDiscord(this, listOf(watch("a", enrolled = false), watch("b", enrolled = false), watch("c", enrolled = false)))
        val queue = queue(api)
        queue.start(listOf("a", "b", "c"))
        advanceTimeBy(1_000)
        queue.cancelJoining()
        advanceUntilIdle()
        assertEquals(listOf("enroll a"), api.calls.filter { it.startsWith("enroll") })
        assertEquals(listOf("a" to ItemStatus.DONE), queue.state.value.items.map { it.id to it.status })
        assertEquals(QueuePhase.IDLE, queue.state.value.phase)
    }

    @Test
    fun cancellingAtTheLimitEmptiesTheQueueAndForgetsTheWait() = runTest {
        val api = FakeDiscord(this, listOf(watch("a", enrolled = false), watch("b", enrolled = false)))
        api.enrollReply = Reply(0, 429, retryAfter = 5000)
        val queue = queue(api)
        queue.start(listOf("a", "b"))
        advanceUntilIdle()
        assertEquals(listOf("enroll a"), api.calls)
        queue.cancelJoining()
        assertEquals(QueueState(), queue.state.value)
    }

    @Test
    fun aRefusedJoinFailsOnlyThatQuestAndIsNotRepeated() = runTest {
        val api = FakeDiscord(this, listOf(watch("a", enrolled = false), watch("b")))
        api.enrollReply = Reply(0, 400, message = "No")
        val queue = queue(api)
        queue.start(listOf("a", "b"))
        advanceUntilIdle()
        assertEquals(1, api.calls.count { it == "enroll a" })
        assertEquals("No", queue.state.value.items.first { it.id == "a" }.reason)
        assertEquals(1, queue.state.value.done)
    }

    @Test
    fun aJoinDiscordShowsLateNeitherFailsNorStopsTheOthers() = runTest {
        val api = FakeDiscord(this, listOf(watch("a", enrolled = false), watch("b")))
        api.acceptsJoins = false
        val queue = queue(api)
        queue.start(listOf("a", "b"))
        advanceUntilIdle()
        assertEquals(1, queue.state.value.done)
        assertEquals(0, queue.state.value.failed)
        assertEquals(listOf("a"), queue.state.value.waiting.map { it.id })
        assertEquals(QueuePhase.PAUSED, queue.state.value.phase)
        assertTrue(queue.state.value.notice!!.contains("confirmed"))
        api.acceptsJoins = true
        queue.resume()
        advanceUntilIdle()
        assertEquals(2, queue.state.value.done)
    }

    @Test
    fun aRestoredLimitIsNotTestedAgainBeforeItEnds() = runTest {
        val api = FakeDiscord(this, listOf(watch("new", enrolled = false), watch("joined")))
        val queue = queue(api)
        queue.restore(QueueState(listOf(QueueItem("new")), QueuePhase.PAUSED, notice = "wait", resumeAt = 5_000_000))
        queue.start(listOf("joined"))
        advanceUntilIdle()
        assertEquals(1, queue.state.value.done)
        assertTrue(api.calls.none { it.startsWith("enroll") })
        assertEquals(5_000_000L, queue.state.value.resumeAt)
    }

    @Test
    fun skippingAJoinedQuestLeavesTheJoiningAlone() = runTest {
        val api = FakeDiscord(this, listOf(watch("a", enrolled = false), watch("b", enrolled = false), watch("joined").copy(target = 5.0)))
        val queue = queue(api)
        queue.start(listOf("a", "b", "joined"))
        advanceTimeBy(1_000)
        queue.skip()
        advanceUntilIdle()
        assertEquals(listOf("enroll a", "enroll b"), api.calls.filter { it.startsWith("enroll") })
        assertEquals(listOf("a", "b"), queue.state.value.items.map { it.id })
        assertEquals(2, queue.state.value.done)
    }

    @Test
    fun anInterruptedJoinWaitsAfterARestart() {
        val saved = QueueState(listOf(QueueItem("a", ItemStatus.JOINING)), QueuePhase.RUNNING)
        assertEquals(ItemStatus.WAITING, saved.restored().items.single().status)
        assertEquals(QueuePhase.PAUSED, saved.restored().phase)
    }

    @Test
    fun notificationCountdownNeverGoesNegative() {
        assertEquals("Almost done", countdownHeadline(-10.0))
        assertEquals("Almost done", countdownHeadline(0.0))
        assertEquals("Almost done", countdownHeadline(Double.NaN))
        assertEquals("Almost done", countdownHeadline(Double.POSITIVE_INFINITY))
        assertEquals("1 sec left", countdownHeadline(0.1))
        assertEquals("45 sec left", countdownHeadline(45.0))
        assertEquals("15 min left", countdownHeadline(900.0))
        assertEquals("1 h 30 min left", countdownHeadline(5400.0))
        val previous = AppLanguage.current
        try {
            AppLanguage.current = AppLanguage.INDONESIAN
            assertEquals("Hampir selesai", countdownHeadline(0.0))
            assertEquals("Sisa 1 dtk", countdownHeadline(0.1))
            assertEquals("Sisa 15 mnt", countdownHeadline(900.0))
        } finally {
            AppLanguage.current = previous
        }
    }

    @Test
    fun runnableCountIgnoresStaleCompletedAndMissingQueueItems() {
        val state = QueueState(
            items = listOf(
                QueueItem("run", ItemStatus.RUNNING),
                QueueItem("wait_ok"),
                QueueItem("done_stale"),
                QueueItem("missing"),
                QueueItem("unjoined")
            ),
            phase = QueuePhase.RUNNING
        )
        val quests = listOf(
            watch("run"),
            watch("wait_ok"),
            watch("done_stale").copy(completed = true),
            watch("unjoined", enrolled = false)
        )
        assertEquals(2, state.runnableCount(quests))
        assertEquals(listOf("wait_ok"), state.nextJoined(quests, "run").map { it.id })
    }

    @Test
    fun switchingAccountDuringPauseDoesNotSendClosingHeartbeatOnNewAccount() = runTest {
        val api = FakeDiscord(this, listOf(play("p").copy(target = 900.0)))
        api.state.value = api.state.value.copy(userId = "userA")
        val queue = queue(api)
        queue.start(listOf("p"))
        advanceTimeBy(5_000)
        queue.pause()
        api.state.value = api.state.value.copy(userId = "userB")
        advanceUntilIdle()
        assertEquals(listOf("beat p false @0"), api.calls)
    }

    @Test
    fun failedClosingBeatStillConfirmsCompletionAndStopStartDoesNotFailNewItem() = runTest {
        val api = FakeDiscord(this, listOf(play("p").copy(target = 20.0)))
        var sent = 0
        api.beatReply = {
            sent++
            when (sent) {
                1 -> Reply(0, 200, value = 20.0, completed = false)
                else -> Reply(0, 429, retryAfter = 5)
            }
        }
        api.onReload = { api.state.update { s -> s.copy(quests = s.quests.map { it.copy(completed = true) }) } }
        val queue = queue(api)
        queue.start(listOf("p"))
        advanceUntilIdle()
        assertEquals(ItemStatus.DONE, queue.state.value.items.single().status)

        val restarted = FakeDiscord(this, listOf(play("p").copy(target = 900.0)))
        var holdClose: kotlinx.coroutines.CompletableDeferred<Reply>? = null
        restarted.beatReply = {
            if (restarted.calls.last().startsWith("beat p true")) {
                val gate = kotlinx.coroutines.CompletableDeferred<Reply>()
                holdClose = gate
                Reply(0, 200)
            } else {
                null
            }
        }
        val q2 = queue(restarted)
        q2.start(listOf("p"))
        advanceTimeBy(5_000)
        q2.stop()
        q2.start(listOf("p"))
        advanceTimeBy(1_000)
        assertEquals(ItemStatus.RUNNING, q2.state.value.items.single().status)
        holdClose?.complete(Reply(0, 200))
    }

    @Test
    fun acceleratedVideoSpeedFallsBackTo1xOn400() = runTest {
        val api = FakeDiscord(this, listOf(watch("w").copy(target = 30.0)))
        var rejectedOnce = false
        api.watchReply = { at ->
            if (!rejectedOnce && at == 20) {
                rejectedOnce = true
                Reply(0, 400, message = "too fast")
            } else {
                null
            }
        }
        val queue = queue(api, videoSpeed = { 4 })
        queue.start(listOf("w"))
        advanceUntilIdle()
        assertEquals(listOf("watch w 20 @5", "watch w 5 @10", "watch w 10 @15", "watch w 15 @20", "watch w 20 @25", "watch w 25 @30", "watch w 30 @35"), api.calls)
        assertEquals(ItemStatus.DONE, queue.state.value.items.single().status)
    }

    @Test
    fun aNewVideoSpeedCountsFromTheNextStepAndTheRunningItemKnowsIt() = runTest {
        val api = FakeDiscord(this, listOf(watch("w").copy(target = 60.0)))
        var speed = 1
        val queue = queue(api, videoSpeed = { speed })
        queue.start(listOf("w"))
        advanceTimeBy(5_100)
        speed = 4
        advanceTimeBy(10_000)
        assertEquals(4, queue.state.value.running?.speed)
        advanceUntilIdle()
        assertEquals(listOf("watch w 5 @5", "watch w 10 @10", "watch w 30 @15"), api.calls.take(3))
        assertEquals(ItemStatus.DONE, queue.state.value.items.single().status)
    }

    @Test
    fun aRefusedSpeedStaysAtOneForThatVideo() = runTest {
        val api = FakeDiscord(this, listOf(watch("w").copy(target = 60.0)))
        api.watchReply = { at -> if (at == 20) Reply(0, 400) else null }
        val queue = queue(api, videoSpeed = { 4 })
        queue.start(listOf("w"))
        advanceTimeBy(6_000)
        assertEquals(1, queue.state.value.running?.speed)
        assertTrue(queue.state.value.running!!.slowed)
    }

    @Test
    fun theLastStepOfAFastVideoIsNotSlowerThanTheRest() = runTest {
        val api = FakeDiscord(this, listOf(watch("w").copy(target = 27.0)))
        val queue = queue(api, videoSpeed = { 4 })
        queue.start(listOf("w"))
        advanceUntilIdle()
        assertEquals(listOf("watch w 20 @5", "watch w 27 @7"), api.calls.take(2))
    }

    @Test
    fun timeLeftFollowsTheSpeedOfVideosOnly() {
        val video = watch("v").copy(target = 100.0, progress = 20.0)
        val game = Quest("g", "g", task = "PLAY_ON_DESKTOP", target = 900.0, enrolled = true)
        assertEquals(20.0, video.timeLeft(4), 0.0)
        assertEquals(10.0, video.timeLeft(4, done = 60.0), 0.0)
        assertEquals(900.0, game.timeLeft(4), 0.0)
        val refused = QueueState(listOf(QueueItem("v", ItemStatus.RUNNING, value = 40.0, speed = 1), QueueItem("g")), QueuePhase.RUNNING)
        assertEquals(960.0, refused.secondsLeft(listOf(video, game), speed = 4), 0.0)
        assertEquals(920.0, refused.copy(items = listOf(QueueItem("v"), QueueItem("g"))).secondsLeft(listOf(video, game), speed = 4), 0.0)
    }
}
