package com.nonquest.app

import com.nonquest.app.discord.PageMessage
import com.nonquest.app.discord.SERVER_PAGE
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState
import com.nonquest.app.discord.cleanToken
import com.nonquest.app.discord.isLockedToken
import com.nonquest.app.discord.desktopSiteAgent
import com.nonquest.app.discord.isDiscordPage
import com.nonquest.app.discord.questDeepLink
import com.nonquest.app.discord.reduce
import com.nonquest.app.discord.tokenScript
import com.nonquest.app.quests.ClaimPlace
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.claimPlace
import com.nonquest.app.quests.claimRound
import com.nonquest.app.quests.durationLabel
import com.nonquest.app.quests.endLabel
import com.nonquest.app.quests.matching
import com.nonquest.app.quests.nextToClaim
import com.nonquest.app.quests.statusLine
import com.nonquest.app.quests.subtitle
import com.nonquest.app.quests.visibleAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestTest {
    private fun quest(id: String, expiresAt: Long = 100) = Quest(id, "Quest $id", task = "WATCH_VIDEO", target = 40.0, expiresAt = expiresAt)
    private val signedIn = SessionState().reduce(PageMessage.Session("signed_in", "1", "sam"), 0)

    @Test
    fun ordersReadyFirstClaimedLastAndHidesExpired() {
        val quests = listOf(
            quest("todo"), quest("old", 10), quest("ready", 10).copy(completed = true),
            quest("claimed").copy(completed = true, claimed = true), quest("joined").copy(enrolled = true)
        )
        assertEquals(listOf("ready", "joined", "todo", "claimed"), quests.visibleAt(50).map { it.id })
    }

    @Test
    fun describesQuests() {
        assertEquals("Watch the video of A for 40 sec and get 700 Orbs.", quest("a").copy(name = "A", orbs = 700).statusLine())
        assertEquals("Play A for 15 min and get Hat.", quest("a").copy(name = "A", reward = "Hat", task = "PLAY_ON_DESKTOP", target = 900.0, enrolled = true).statusLine())
        assertEquals("Unknown task", quest("a").copy(task = "NEW").statusLine())
        assertEquals(1, listOf(quest("a"), quest("b")).matching(" quest B ").size)
    }

    @Test
    fun parsesOnlyKnownMessages() {
        val parsed = PageMessage.parse("""{"type":"quests","quests":[{"id":"1","name":"A","extra":true}]}""")
        assertEquals("A", (parsed as PageMessage.Quests).quests.single().name)
        listOf(null, "", "[]", """{"type":"run"}""", """{"type":"quests"}""").forEach { assertNull(PageMessage.parse(it)) }
    }

    @Test
    fun clearsQuestsWhenTheAccountChangesOrSignsOut() {
        val loaded = signedIn.reduce(PageMessage.Quests(listOf(quest("a"))), 5)
        assertEquals(1, loaded.reduce(PageMessage.Session("signed_in", "1", "sam"), 6).quests.size)
        assertTrue(loaded.reduce(PageMessage.Session("signed_in", "2", "other"), 6).quests.isEmpty())
        assertEquals(SessionState(SessionPhase.SIGNED_OUT), loaded.reduce(PageMessage.Session("signed_out"), 6))
    }

    @Test
    fun ignoresQuestsBeforeSignInAndKeepsListOnError() {
        assertTrue(SessionState().reduce(PageMessage.Quests(listOf(quest("a"))), 5).quests.isEmpty())
        val failed = signedIn.reduce(PageMessage.Quests(listOf(quest("a"))), 5).reduce(PageMessage.Error(429), 6)
        assertEquals(1, failed.quests.size)
        assertTrue(failed.problem!!.contains("Too many requests"))
    }

    @Test
    fun aRefreshKeepsTheJoinLimitDiscordGave() {
        val limited = signedIn.copy(enrollBlockedUntil = 9_000)
        assertEquals(9_000, limited.reduce(PageMessage.Quests(emptyList(), enrollBlockedUntil = 0), 5).enrollBlockedUntil)
        assertEquals(0, limited.reduce(PageMessage.Session("signed_in", "2", "other"), 6).enrollBlockedUntil)
    }

    @Test
    fun trustsOnlyTheDiscordOrigin() {
        assertTrue(isDiscordPage("https://discord.com/channels/@me"))
        assertEquals("discord://app/quests/12345", questDeepLink("12345"))
        assertTrue(isDiscordPage(SERVER_PAGE))
        assertTrue(runCatching { questDeepLink("../x") }.isFailure)
        listOf(
            null, "http://discord.com", "https://discord.com.evil.com", "https://evil.com/discord.com",
            "https://x@discord.com", "https://discord.com:444", "https://ptb.discord.com", "javascript:alert(1)"
        ).forEach { assertFalse(it.toString(), isDiscordPage(it)) }
    }

    @Test
    fun keepsTheRealBrowserVersion() {
        val agent = desktopSiteAgent("Mozilla/5.0 (Linux; Android 17; wv) Chrome/159.0.8154.107 Mobile Safari/537.36")
        assertTrue(agent.contains("Chrome/159.0.8154.107"))
        assertFalse(agent.contains("Mobile"))
    }

    @Test
    fun takesOnlyTokensThatAreSafeInsideAScript() {
        val dots = "a".repeat(24) + ".Bc-_9z." + "x".repeat(38)
        val escaped = "a".repeat(24) + """\.Bc\-\_9z\.""" + "x".repeat(38)
        val locked = "dQw4w9WgXcQ:" + "aB/+".repeat(30) + "="
        assertEquals(dots, cleanToken("  \"$dots\"\n"))
        assertEquals(dots, cleanToken(" `$escaped` "))
        assertEquals(dots, cleanToken("authorization: $dots"))
        assertTrue(tokenScript(dots).contains("JSON.stringify('$dots')"))
        assertNull(cleanToken(locked))
        assertTrue(isLockedToken(" `$locked` "))
        listOf("", "abc", "short", "$dots');alert(1)//", dots.replace('.', ' ')).forEach { assertNull(cleanToken(it)) }
    }

    @Test
    fun shortTimesStayInSeconds() {
        assertEquals("35 sec of 70 sec, 35 sec left", quest("a").copy(target = 70.0, progress = 35.0, enrolled = true).statusLine())
        assertEquals(listOf("1 min", "2 min", "3 min"), listOf(60.0, 120.0, 150.0).map(::durationLabel))
        assertEquals(listOf("59 min", "1 h", "2 h 20 min"), listOf(3540.0, 3600.0, 8400.0).map(::durationLabel))
    }

    @Test
    fun rowsSayWhatAQuestIsAndWhenItEnds() {
        val now = 1_800_000_000_000
        val hour = 3_600_000L
        val quest = Quest("1", "Werwulf", game = "In Theaters December 25", task = "WATCH_VIDEO", target = 60.0, expiresAt = now + 5 * hour)
        assertEquals("Werwulf (In Theaters December 25)", quest.subtitle())
        assertEquals("Marvel Rivals Trailer", quest.copy(name = "Marvel Rivals Trailer", game = "Marvel Rivals").subtitle())
        assertEquals("ends in 5 h", quest.endLabel(now))
        assertNull(quest.copy(expiresAt = 0).endLabel(now))
        assertEquals("9 min of 15 min, 6 min left", quest.copy(task = "PLAY_ON_DESKTOP", target = 900.0, progress = 562.0, enrolled = true).statusLine())
        assertTrue(quest.copy(completed = true, claimUntil = now + 30 * 24 * hour).statusLine().startsWith("Claim before "))
    }

    @Test
    fun showsOnlyRewardsThatCanStillBeClaimed() {
        val now = 1_000L
        val done = Quest("1", "a", completed = true, expiresAt = 500, claimUntil = 2_000)
        val list = listOf(done, done.copy(id = "2", claimUntil = 900), done.copy(id = "3", claimed = true, expiresAt = 2_000), done.copy(id = "4", claimed = true))
        assertEquals(listOf("1", "3"), list.visibleAt(now).map { it.id })
        assertEquals(1, list.visibleAt(now).count { it.readyToClaim })
    }

    @Test
    fun aFailedBalanceKeepsTheLastOne() {
        val known = signedIn.reduce(PageMessage.Quests(emptyList(), orbs = 700), 1)
        assertEquals(700, known.reduce(PageMessage.Quests(emptyList(), orbs = -1), 2).orbs)
    }

    @Test
    fun aClaimRoundKeepsItsOrderAndSkipsWhatIsClaimed() {
        val ready = listOf("a", "b", "c").map { quest(it).copy(completed = true) }
        val round = claimRound(emptyList(), ready + quest("open"), "b", 50)
        assertEquals(listOf("a", "b", "c"), round)
        assertEquals("c", ready.nextToClaim("b")?.id)
        assertEquals("a", ready.nextToClaim("c")?.id)
        val later = ready.map { if (it.id == "b") it.copy(claimed = true) else it }
        assertEquals(round, claimRound(round, later, "b", 50))
        assertEquals("c", later.nextToClaim("a")?.id)
        assertNull(later.filter { it.id == "b" }.nextToClaim("b"))
        assertNull(listOf(ready.first()).nextToClaim("a"))
    }

    @Test
    fun asksWhereToClaimOnlyWhenThereIsAChoice() {
        assertNull(claimPlace(null, appInstalled = true))
        assertEquals(ClaimPlace.APP, claimPlace(ClaimPlace.APP, appInstalled = true))
        assertEquals(ClaimPlace.HERE, claimPlace(ClaimPlace.HERE, appInstalled = true))
        listOf(null, ClaimPlace.APP, ClaimPlace.HERE).forEach { assertEquals(ClaimPlace.HERE, claimPlace(it, appInstalled = false)) }
    }
}
