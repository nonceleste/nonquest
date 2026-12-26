package com.nonquest.app

import com.nonquest.app.discord.PageMessage
import com.nonquest.app.quests.AchievementDiscord
import com.nonquest.app.quests.AchievementResult
import com.nonquest.app.quests.AchievementRunner
import com.nonquest.app.quests.DiscordsaysApi
import com.nonquest.app.quests.DiscordsaysClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementRunnerTest {
    private val appId = "123456789012345678"
    private val questId = "987654321"

    private class FakeDiscord : AchievementDiscord {
        val calls = mutableListOf<String>()
        var snapshot = PageMessage.OAuth(1, ok = true, ids = listOf("11"))
        var start = PageMessage.OAuth(2, ok = true, code = "code1", ticket = "tkt1")
        var revoke = PageMessage.OAuth(3, ok = true, revoked = 1, remaining = 0)

        override suspend fun oauthSnapshot(appId: String): PageMessage.OAuth {
            calls += "snapshot"
            return snapshot
        }

        override suspend fun oauthStart(appId: String): PageMessage.OAuth {
            calls += "start"
            return start
        }

        override suspend fun oauthRevoke(appId: String, keepIds: Set<String>): PageMessage.OAuth {
            calls += "revoke:${keepIds.joinToString(",")}"
            return revoke
        }
    }

    private class FakeDiscordsays : DiscordsaysApi {
        var authResult: Result<String> = Result.success("ds_tok")
        var progressResult: Result<Unit> = Result.success(Unit)
        override suspend fun authorize(appId: String, questId: String, code: String, ticket: String) = authResult
        override suspend fun submitProgress(appId: String, questId: String, dsToken: String, ticket: String, target: Int) = progressResult
    }

    @Test
    fun refusesWithoutConsentAndAbortsIfSnapshotFails() = runTest {
        val discord = FakeDiscord()
        val runner = AchievementRunner(discord, FakeDiscordsays())
        assertTrue(runner.run(appId, questId, 1, consented = false) is AchievementResult.Failed)
        assertTrue(discord.calls.isEmpty())

        discord.snapshot = PageMessage.OAuth(1, ok = false, status = 500, message = "no snapshot")
        val failed = runner.run(appId, questId, 1, consented = true)
        assertTrue(failed is AchievementResult.Failed)
        assertEquals(listOf("snapshot"), discord.calls)
    }

    @Test
    fun alwaysRevokesAndKeepsCleanupWarningEvenWhenAuthorizeFails() = runTest {
        val discord = FakeDiscord()
        discord.revoke = PageMessage.OAuth(3, ok = false, message = "manual revoke")
        val ds = FakeDiscordsays().apply { authResult = Result.failure(IllegalStateException("ds 500")) }
        val result = AchievementRunner(discord, ds).run(appId, questId, 1, consented = true)
        assertTrue(result is AchievementResult.Failed)
        assertEquals("ds 500", (result as AchievementResult.Failed).reason)
        assertNotNull(result.cleanupWarning)
        assertEquals(listOf("snapshot", "start", "revoke:11"), discord.calls)
    }

    @Test
    fun completesAndReportsRevokedCount() = runTest {
        val discord = FakeDiscord()
        val result = AchievementRunner(discord, FakeDiscordsays()).run(appId, questId, 1, consented = true)
        assertEquals(AchievementResult.Completed(revoked = 1, cleanupWarning = null), result)
        assertEquals(listOf("snapshot", "start", "revoke:11"), discord.calls)

        discord.revoke = PageMessage.OAuth(3, ok = true, revoked = 0, remaining = 0)
        val warned = AchievementRunner(discord, FakeDiscordsays()).run(appId, questId, 1, consented = true)
        assertNotNull((warned as AchievementResult.Completed).cleanupWarning)
    }

    @Test
    fun discordsaysAllowlistRejectsUnsafeUrlsAndTickets() {
        assertEquals("https://$appId.discordsays.com/.proxy/acf/authorize", DiscordsaysClient.allowedUrl(appId, "authorize"))
        assertEquals("https://$appId.discordsays.com/.proxy/acf/quest/progress", DiscordsaysClient.allowedUrl(appId, "progress"))
        assertTrue(runCatching { DiscordsaysClient.allowedUrl("evil.com", "authorize") }.isFailure)
        assertTrue(runCatching { DiscordsaysClient.allowedUrl(appId, "other") }.isFailure)
        assertTrue(runCatching { DiscordsaysClient.buildReferrer(appId, "bad\r\nheader") }.isFailure)
    }
}
