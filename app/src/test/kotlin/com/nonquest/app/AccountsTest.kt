package com.nonquest.app

import com.nonquest.app.accounts.Accounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountsTest {
    private val one = Accounts.first("Default", signedIn = true)
    private val two = one.add("p_2", "  Work  ")

    @Test
    fun addingKeepsTheFirstAccountSignedInAndOpensTheNewOne() {
        assertEquals("p_2", two.activeId)
        assertEquals("Work", two.active.name)
        assertFalse(two.active.signedIn)
        assertTrue(two.others.single().signedIn)
    }

    @Test
    fun suggestsAFreeNameAndIgnoresBlankNames() {
        assertEquals("Profile 2", one.suggestedName())
        assertEquals("Profile 2", one.add("p_3", "   ").active.name)
        assertSame(two, two.rename("p_2", "   "))
        assertEquals(30, two.rename("p_2", "x".repeat(99)).active.name.length)
    }

    @Test
    fun deletingTheActiveAccountFallsBackAndTheLastOneStays() {
        val left = two.remove("p_2")
        assertEquals("Default", left.activeId)
        assertEquals(setOf("p_2"), left.pendingDelete)
        assertSame(left, left.remove("Default"))
        assertSame(two, two.remove("missing"))
        assertEquals("p_2", two.remove("Default").activeId)
    }

    @Test
    fun rejectsBrokenSavedData() {
        assertFalse(one.copy(activeId = "gone").isValid())
        assertFalse(one.copy(list = one.list + one.list).isValid())
        assertSame(one, one.activate("gone"))
    }
}
