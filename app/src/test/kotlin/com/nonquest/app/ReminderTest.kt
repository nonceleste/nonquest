package com.nonquest.app

import com.nonquest.app.accounts.Account
import com.nonquest.app.notice.dueReminders
import com.nonquest.app.notice.nextReminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderTest {
    private val hour = 3_600_000L
    private val now = 1_800_000_000_000
    private fun account(until: Long?, reminded: Long? = null) = Account("a", "A", signedIn = true, rewardUntil = until, remindedOf = reminded)

    @Test
    fun remindsTwoDaysAheadAndNotRightAfterTheAppWasOpen() {
        assertEquals(now + 52 * hour, nextReminder(listOf(account(now + 100 * hour)), now))
        assertEquals(now + 12 * hour, nextReminder(listOf(account(now + 30 * hour)), now))
        assertEquals(now + 4 * hour, nextReminder(listOf(account(now + 5 * hour)), now))
        assertEquals(now + hour / 60, nextReminder(listOf(account(now + hour / 2)), now))
    }

    @Test
    fun staysQuietWhenThereIsNothingToSay() {
        val quiet = listOf(account(null), account(now - hour), account(now + 9 * hour, reminded = now + 9 * hour), account(now + 9 * hour).copy(signedIn = false))
        assertNull(nextReminder(quiet, now))
        assertEquals(emptyList<Account>(), dueReminders(quiet, now))
        assertEquals(emptyList<Account>(), dueReminders(listOf(account(now + 100 * hour)), now))
    }

    @Test
    fun isDueAtTheTimeItWasPlannedForAndAgainForANewDeadline() {
        val planned = account(now + 100 * hour)
        assertEquals(1, dueReminders(listOf(planned), nextReminder(listOf(planned), now)!!).size)
        assertEquals(1, dueReminders(listOf(account(now + 20 * hour, reminded = now + 9 * hour)), now).size)
    }
}
