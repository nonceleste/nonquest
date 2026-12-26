package com.nonquest.app

import com.nonquest.app.accounts.Account
import com.nonquest.app.accounts.Accounts
import com.nonquest.app.quests.ClaimPlace
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountsTest {
    @Test
    fun addsUpOrbsOnlyForSeveralAccounts() {
        val a = Account("a", "A", signedIn = true, orbs = 700)
        assertNull(Accounts(listOf(a, Account("b", "B")), "a").totalOrbs)
        assertEquals(900, Accounts(listOf(a, a.copy(id = "b", orbs = 200), a.copy(id = "c", signedIn = false)), "a").totalOrbs)
    }

    @Test
    fun showsTheDiscordNameUnlessTheUserPickedOne() {
        val account = Account("a", "Profile 1")
        assertEquals("Profile 1", account.title)
        assertEquals("Mira", account.copy(userName = "Mira").title)
        assertEquals("Work", account.copy(name = "Work", userName = "Mira").title)
    }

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
    fun eachProfileKeepsItsOwnClaimPlace() {
        val mixed = two.update("p_2") { it.copy(claimPlace = ClaimPlace.HERE) }
        assertNull(mixed.others.single().claimPlace)
        val moved = mixed.withClaimPlace(ClaimPlace.APP)
        assertEquals(ClaimPlace.HERE, moved.active.claimPlace)
        assertEquals(ClaimPlace.APP, moved.others.single().claimPlace)
        assertNull(moved.add("p_3", "New").active.claimPlace)
        val saved = Json.encodeToString(Accounts.serializer(), moved)
        assertEquals(moved, Json.decodeFromString(Accounts.serializer(), saved))
    }

    @Test
    fun rejectsBrokenSavedData() {
        assertFalse(one.copy(activeId = "gone").isValid())
        assertFalse(one.copy(list = one.list + one.list).isValid())
        assertSame(one, one.activate("gone"))
    }
}
