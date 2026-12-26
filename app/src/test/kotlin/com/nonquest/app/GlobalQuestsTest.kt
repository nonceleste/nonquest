package com.nonquest.app

import com.nonquest.app.quests.GLOBAL_POLL_MIN_MS
import com.nonquest.app.quests.GLOBAL_POLL_MS
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.RegionAvailability
import com.nonquest.app.quests.RegionRule
import com.nonquest.app.quests.TaskKind
import com.nonquest.app.quests.asQuest
import com.nonquest.app.quests.availabilityFor
import com.nonquest.app.quests.detectNewAccountQuests
import com.nonquest.app.quests.detectNewSupportedQuests
import com.nonquest.app.quests.isViewOnly
import com.nonquest.app.quests.mergeGlobalCatalog
import com.nonquest.app.quests.nextGlobalPollAt
import com.nonquest.app.quests.normalizeCountryCode
import com.nonquest.app.quests.parseGlobalQuests
import com.nonquest.app.quests.parseGlobalRegions
import com.nonquest.app.quests.taskKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalQuestsTest {
    @Test
    fun normalizesCountriesAndEnforcesExcludeOverInclude() {
        assertEquals("GB", normalizeCountryCode("uk"))
        assertEquals("", normalizeCountryCode("USA"))
        val rule = RegionRule(isGlobal = true, include = setOf("ID", "US"), exclude = setOf("ID"))
        assertEquals(RegionAvailability.OTHER_REGION, rule.availabilityFor("ID"))
        assertEquals(RegionAvailability.AVAILABLE, rule.availabilityFor("US"))
        assertEquals(RegionAvailability.AVAILABLE, rule.availabilityFor("JP"))
        assertEquals(RegionAvailability.OTHER_REGION, RegionRule(include = setOf("US")).availabilityFor("ID"))
        assertEquals(RegionAvailability.UNKNOWN, RegionRule().availabilityFor("ID"))
    }

    @Test
    fun parsesQuestsAndBothRegionShapes() {
        val quests = parseGlobalQuests("""[{"id":"101","config":{"messages":{"quest_name":"Harbor","game_title":"Harbor Kings"},"expires_at":"2099-01-01T00:00:00Z","task_config_v2":{"tasks":{"PLAY_ON_DESKTOP":{}}},"rewards_config":{"rewards":[{"orb_quantity":700,"messages":{"name":"Orbs"}}]}}},{"id":"bad","name":"Skip"}]""")!!
        assertEquals(1, quests.size)
        assertEquals(700, quests.single().orbs)
        assertNull(parseGlobalQuests("""{"error":"bad"}"""))

        val regions = parseGlobalRegions("""{"quests":[{"quest_id":"101","countries":{"include":["UK","ID"],"exclude":["FR"]},"show_age_gate":true},{"quest_id":"102","countries":["US"],"is_global":false}]}""")!!
        assertEquals(RegionAvailability.AVAILABLE, regions["101"]!!.availabilityFor("GB"))
        assertEquals(RegionAvailability.OTHER_REGION, regions["101"]!!.availabilityFor("FR"))
        assertEquals(true, regions["101"]!!.ageGate)
        assertEquals(RegionAvailability.AVAILABLE, regions["102"]!!.availabilityFor("US"))
        assertEquals(RegionAvailability.OTHER_REGION, regions["102"]!!.availabilityFor("ID"))
    }

    @Test
    fun readsTheShapeTheCatalogSendsToday() {
        val regions = parseGlobalRegions("""{"quests":[
            {"id":"1","show_age_gate":true,"is_global":false,"regions":{"include":["ID","UK"],"exclude":[]}},
            {"id":"2","show_age_gate":false,"is_global":true,"regions":{"include":[],"exclude":[]}},
            {"id":"3","show_age_gate":false,"is_global":false,"regions":{"include":[],"exclude":[]}}
        ]}""")!!
        assertEquals(RegionAvailability.AVAILABLE, regions["1"]!!.availabilityFor("ID"))
        assertEquals(RegionAvailability.AVAILABLE, regions["1"]!!.availabilityFor("GB"))
        assertEquals(RegionAvailability.OTHER_REGION, regions["1"]!!.availabilityFor("US"))
        assertEquals(RegionAvailability.AVAILABLE, regions["2"]!!.availabilityFor("US"))
        assertEquals(RegionAvailability.UNKNOWN, regions["3"]!!.availabilityFor("US"))
    }

    @Test
    fun drawsPicturesOnlyFromDiscord() {
        val quests = parseGlobalQuests("""[
            {"id":"1","config":{"messages":{"quest_name":"A"},"assets":{"hero":"quests/1/2.jpg","logotype":"PLACEHOLDER","logotype_dark":"quests/1/3.png"},"task_config_v2":{"tasks":{"WATCH_VIDEO_ON_MOBILE":{}}}}},
            {"id":"2","config":{"messages":{"quest_name":"B"},"assets":{"hero":"https://example.com/x.jpg","quest_bar_hero":"quests/../x.jpg"}}}
        ]""")!!
        assertEquals("https://cdn.discordapp.com/quests/1/2.jpg?format=webp&width=1320&height=370", quests[0].hero)
        assertEquals("https://cdn.discordapp.com/quests/1/3.png?format=webp&quality=lossless&width=480", quests[0].logo)
        assertEquals(TaskKind.WATCH, quests[0].asQuest().taskKind)
        assertEquals("", quests[1].hero)
    }

    @Test
    fun silentSeedsFirstThenNotifiesOnlySupportedNonExpiredQuests() {
        val quests = parseGlobalQuests("""[
            {"id":"1","name":"Old Global","expires_at":"2099-01-01T00:00:00Z"},
            {"id":"2","name":"Expired Global","expires_at":"2020-01-01T00:00:00Z"},
            {"id":"3","name":"US Only","expires_at":"2099-01-01T00:00:00Z"},
            {"id":"4","name":"New ID","expires_at":"2099-01-01T00:00:00Z"}
        ]""")!!
        val regions = parseGlobalRegions("""{"quests":[
            {"quest_id":"1","is_global":true},
            {"quest_id":"2","is_global":true},
            {"quest_id":"3","countries":{"include":["US"]}},
            {"quest_id":"4","countries":{"include":["ID"]}}
        ]}""")!!
        val merged = mergeGlobalCatalog(quests, regions, now = 1_700_000_000_000L)
        val (seededIds, firstAlert) = detectNewSupportedQuests(merged, emptySet(), seeded = false, country = "ID", now = 1_700_000_000_000L)
        assertTrue(firstAlert.isEmpty())
        assertEquals(setOf("1", "3", "4"), seededIds)

        val (_, secondAlert) = detectNewSupportedQuests(merged, setOf("1"), seeded = true, country = "ID", now = 1_700_000_000_000L)
        assertEquals(listOf("4"), secondAlert.map { it.id })

        val usOnly = merged.first { it.id == "3" }
        val idAvail = merged.first { it.id == "4" }
        assertTrue(usOnly.isViewOnly(setOf("3"), "ID"))
        assertTrue(idAvail.isViewOnly(emptySet(), "ID"))
        assertFalse(idAvail.isViewOnly(setOf("4"), "ID"))
    }

    @Test
    fun handlesOffsetTimestampsMalformedEntriesAndBlankCountryWithExcludes() {
        val quests = parseGlobalQuests("""[
            {"id":"1","name":{"unexpected":true}},
            {"id":"2","name":"Valid Offset","expires_at":"2099-01-01T00:00:00+00:00"},
            {"id":"3","name":"Bad Date","expires_at":"not-a-date"}
        ]""")!!
        assertEquals(listOf("2"), quests.map { it.id })
        assertTrue(quests.single().expiresAt > 0L)
        assertEquals(RegionAvailability.UNKNOWN, RegionRule(isGlobal = true, exclude = setOf("US")).availabilityFor(""))
        val oldSeen = (1..520).map { it.toString() }.toSet()
        val (nextSeen, _) = detectNewSupportedQuests(
            listOf(
                quests.single().copy(id = "999", region = RegionRule(isGlobal = true)),
                quests.single().copy(id = "1000", region = RegionRule())
            ),
            oldSeen,
            seeded = true,
            country = "ID",
            now = 1_700_000_000_000L
        )
        assertTrue("999" in nextSeen)
        assertFalse("1000" in nextSeen)
        assertEquals(500, nextSeen.size)
    }

    @Test
    fun notifiesUnknownRegionQuestWhenConfirmedOnAccountAndDetectsNewAccountQuests() {
        val now = 1_700_000_000_000L
        val quests = parseGlobalQuests("""[
            {"id":"10","name":"Unknown On Account","expires_at":"2099-01-01T00:00:00Z"},
            {"id":"11","name":"Unknown Elsewhere","expires_at":"2099-01-01T00:00:00Z"}
        ]""")!!
        val (seenWithAccount, freshWithAccount) = detectNewSupportedQuests(
            quests,
            seenIds = emptySet(),
            seeded = true,
            country = "ID",
            now = now,
            accountQuestIds = setOf("10")
        )
        assertEquals(listOf("10"), freshWithAccount.map { it.id })
        assertTrue("10" in seenWithAccount)
        assertFalse("11" in seenWithAccount)

        val accountList = listOf(
            Quest("1", "Old", expiresAt = now + 10_000),
            Quest("2", "Done", completed = true, expiresAt = now + 10_000),
            Quest("3", "Joined", enrolled = true, expiresAt = now + 10_000),
            Quest("4", "Expired", expiresAt = now - 10_000),
            Quest("5", "Brand New", expiresAt = now + 10_000)
        )
        val (acctSeed, firstAcct) = detectNewAccountQuests(accountList.take(1), emptySet(), seeded = false, now = now)
        assertTrue(firstAcct.isEmpty())
        assertEquals(setOf("1"), acctSeed)

        val (acctNext, freshAcct) = detectNewAccountQuests(accountList, acctSeed, seeded = true, now = now)
        assertEquals(listOf("5"), freshAcct.map { it.id })
        assertTrue(setOf("1", "2", "3", "5").all { it in acctNext })
        assertFalse("4" in acctNext)
    }

    @Test
    fun schedulesNextGlobalPollOnlyWhenEnabledAndNeverTightLoops() {
        val now = 1_700_000_000_000L
        assertNull(nextGlobalPollAt(enabled = false, syncedAt = now, now = now))
        assertEquals(now + GLOBAL_POLL_MS, nextGlobalPollAt(enabled = true, syncedAt = 0L, now = now))
        assertEquals(now + GLOBAL_POLL_MS, nextGlobalPollAt(enabled = true, syncedAt = now, now = now))
        assertEquals(now + GLOBAL_POLL_MIN_MS, nextGlobalPollAt(enabled = true, syncedAt = now - GLOBAL_POLL_MS * 2, now = now))
    }
}
