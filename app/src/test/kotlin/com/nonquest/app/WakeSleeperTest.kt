package com.nonquest.app

import com.nonquest.app.queue.awaitDeadline
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WakeSleeperTest {
    @Test
    fun wakesWhenExternalAlarmFiresEvenIfInProcessTimerIsFrozen() = runTest {
        var now = 1_000L
        var trigger: (() -> Unit)? = null
        var cancelled = false
        var done = false

        val job = launch {
            awaitDeadline(
                millis = 20_000L,
                now = { now },
                wait = { CompletableDeferred<Unit>().await() },
                scheduleWake = { _, onWake ->
                    trigger = onWake
                    { cancelled = true }
                }
            )
            done = true
        }

        runCurrent()
        assertFalse(done)
        assertFalse(cancelled)

        now = 21_000L
        trigger!!.invoke()
        runCurrent()

        assertTrue(done)
        assertTrue(cancelled)
        job.join()
    }

    @Test
    fun enforcesFullElapsedFloorWhenAlarmFiresEarly() = runTest {
        var now = 5_000L
        var trigger: (() -> Unit)? = null
        val waited = mutableListOf<Long>()
        var done = false

        val job = launch {
            awaitDeadline(
                millis = 5_000L,
                now = { now },
                wait = { ms ->
                    waited += ms
                    delay(ms)
                    now += ms
                },
                scheduleWake = { _, onWake ->
                    trigger = onWake
                    {}
                }
            )
            done = true
        }

        runCurrent()
        now = 9_700L
        trigger!!.invoke()
        runCurrent()
        assertFalse(done)
        assertEquals(listOf(5_000L, 300L), waited)

        advanceTimeBy(300L)
        runCurrent()
        assertTrue(done)
        assertEquals(10_000L, now)
        job.join()
    }

    @Test
    fun cancelsAlarmWhenCoroutineIsCancelled() = runTest {
        var cancelled = false
        val job = launch {
            awaitDeadline(
                millis = 20_000L,
                now = { 0L },
                wait = { delay(it) },
                scheduleWake = { _, _ -> { cancelled = true } }
            )
        }
        runCurrent()
        assertFalse(cancelled)
        job.cancel()
        runCurrent()
        assertTrue(cancelled)
    }
}
