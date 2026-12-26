package com.nonquest.app

import com.nonquest.app.discord.DISCORD_HOME
import com.nonquest.app.discord.DISCORD_SIGN_IN
import com.nonquest.app.discord.DiagEvent
import com.nonquest.app.discord.Diagnostics
import com.nonquest.app.discord.PageMessage
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.TokenSignIn
import com.nonquest.app.discord.tokenConsoleSnippet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenSignInTest {
    @Test
    fun handsOutTokenOnceOnExactSignInUrl() {
        val flow = TokenSignIn()
        val id = flow.start("abc.def.ghi")
        assertTrue(flow.isCurrent(id))
        assertNull(flow.take(DISCORD_HOME))
        assertNull(flow.take("$DISCORD_SIGN_IN?x=1"))
        assertEquals("abc.def.ghi", flow.take(DISCORD_SIGN_IN))
        assertNull(flow.take(DISCORD_SIGN_IN))
        assertFalse(flow.isCurrent(id))
    }

    @Test
    fun cancelAndNewStartInvalidateOlderWipeCallback() {
        val flow = TokenSignIn()
        val first = flow.start("one")
        val second = flow.start("two")
        assertFalse(flow.isCurrent(first))
        assertTrue(flow.isCurrent(second))
        flow.cancel()
        assertFalse(flow.isCurrent(second))
        assertNull(flow.take(DISCORD_SIGN_IN))
    }

    @Test
    fun judgesRefusalAndClearsOnQuestsOrError() {
        val flow = TokenSignIn()
        flow.start("tok")
        flow.take(DISCORD_SIGN_IN)
        assertNull(flow.refused(PageMessage.Session("signed_in", "1", "a"), SessionPhase.SIGNED_IN))
        assertEquals(true, flow.refused(PageMessage.Session("signed_out"), SessionPhase.SIGNED_OUT))
        assertNull(flow.refused(PageMessage.Session("signed_out"), SessionPhase.SIGNED_OUT))

        flow.start("tok2")
        flow.take(DISCORD_SIGN_IN)
        assertEquals(false, flow.refused(PageMessage.Error(500), SessionPhase.SIGNED_IN))
        assertNull(flow.refused(PageMessage.Session("signed_out"), SessionPhase.SIGNED_OUT))

        flow.start("tok3")
        flow.take(DISCORD_SIGN_IN)
        assertEquals(false, flow.refused(PageMessage.Quests(emptyList()), SessionPhase.SIGNED_IN))
        assertNull(flow.refused(PageMessage.Session("signed_out"), SessionPhase.SIGNED_OUT))
    }

    @Test
    fun ringBufferCapsLinesWithoutStringPayloads() {
        var t = 0L
        val log = Diagnostics(now = { ++t }, size = 2)
        log.record(DiagEvent.SIGN_IN_START)
        log.record(DiagEvent.WIPED)
        log.record(DiagEvent.PAGE_ERROR, -2)
        assertEquals("2 WIPED 0\n3 PAGE_ERROR -2", log.export())
    }

    @Test
    fun consoleSnippetAvoidsChatMarkdownDelimiters() {
        val snippet = tokenConsoleSnippet()
        assertFalse(snippet.contains("||"))
        assertFalse(snippet.contains("~~"))
        assertFalse(snippet.contains("**"))
        assertFalse(snippet.contains("__"))
        assertFalse(snippet.contains("`"))
        assertTrue(snippet.contains("window.webpackChunkdiscord_app?.push("))
    }
}
