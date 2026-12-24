package com.nonquest.app

import com.nonquest.app.discord.PageMessage
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState
import com.nonquest.app.discord.desktopSiteAgent
import com.nonquest.app.discord.isDiscordPage
import com.nonquest.app.discord.reduce
import com.nonquest.app.quests.statusLine
import com.nonquest.app.quests.subtitle
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.matching
import com.nonquest.app.quests.statusLine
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
        assertEquals("Watch, 40 sec", quest("a").statusLine())
        assertEquals("Play on a computer, 15 min, joined", quest("a").copy(task = "PLAY_ON_DESKTOP", target = 900.0, enrolled = true).statusLine())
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
        assertTrue(failed.problem!!.contains("slow down"))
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
    fun rowsSayWhatAQuestIsAndWhenItEnds() {
        val now = 1_800_000_000_000
        val hour = 3_600_000L
        val quest = Quest("1", "Werwulf", game = "In Theaters December 25", task = "WATCH_VIDEO", target = 60.0, expiresAt = now + 5 * hour)
        assertEquals("Werwulf (In Theaters December 25)", quest.subtitle())
        assertEquals("Marvel Rivals Trailer", quest.copy(name = "Marvel Rivals Trailer", game = "Marvel Rivals").subtitle())
        assertEquals("Watch, 1 min, ends in 5 h", quest.statusLine(now))
        assertEquals("Watch, 1 min, joined", quest.copy(enrolled = true, expiresAt = 0).statusLine(now))
        assertEquals("Play on PC or console, 5 min of 15 min, joined", quest.copy(task = "PLAY_ON_DESKTOP", console = true, target = 900.0, progress = 300.0, enrolled = true, expiresAt = 0).statusLine(now))
        assertTrue(quest.copy(completed = true, claimUntil = now + 30 * 24 * hour).statusLine(now).startsWith("Claim before "))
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
}
