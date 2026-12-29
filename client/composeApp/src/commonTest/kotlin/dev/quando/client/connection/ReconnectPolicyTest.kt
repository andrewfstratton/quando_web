package dev.quando.client.connection

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReconnectPolicyTest {

    private class FakeClock(var nowMillis: Long = 0L) : Clock {
        override fun nowMillis(): Long = nowMillis

        fun advance(millis: Long) {
            nowMillis += millis
        }
    }

    @Test
    fun testInitialDelayIsOneSecond() {
        val policy = ReconnectPolicy(clock = FakeClock())

        assertEquals(1000L, policy.currentDelayMillis)
        assertEquals(1000L, policy.onDisconnected())
    }

    @Test
    fun testDelayDoublesPerFailedAttempt() {
        val policy = ReconnectPolicy(clock = FakeClock())

        assertEquals(1000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(2000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(4000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(8000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(16000L, policy.onDisconnected())
    }

    @Test
    fun testDelayIsCappedAtThirtySeconds() {
        val policy = ReconnectPolicy(clock = FakeClock())

        // Grow through the doubling sequence until the cap is hit.
        assertEquals(1000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(2000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(4000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(8000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(16000L, policy.onDisconnected())
        policy.onAttemptFailed()
        // 16000 * 2 = 32000 would exceed the cap.
        assertEquals(30000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(30000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(30000L, policy.onDisconnected())
    }

    @Test
    fun testDelayNeverExceedsCap() {
        val policy = ReconnectPolicy(clock = FakeClock())

        repeat(20) {
            assertTrue(policy.onDisconnected() <= 30000L)
            policy.onAttemptFailed()
        }
    }

    @Test
    fun testDelayResetsAfterSuccessfulOpen() {
        val policy = ReconnectPolicy(clock = FakeClock())

        // Grow the delay over several failed attempts...
        assertEquals(1000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(2000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(4000L, policy.onDisconnected())
        policy.onAttemptFailed()

        // ...then a successful open resets to the initial delay.
        policy.onConnected()
        assertEquals(1000L, policy.currentDelayMillis)
        assertEquals(1000L, policy.onDisconnected())
    }

    @Test
    fun testDelayGrowsAgainAfterReset() {
        val policy = ReconnectPolicy(clock = FakeClock())

        // First outage: grow, then recover.
        assertEquals(1000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(2000L, policy.onDisconnected())
        policy.onConnected()

        // A subsequent outage starts from the initial delay again.
        assertEquals(1000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(2000L, policy.onDisconnected())
    }

    @Test
    fun testNextAttemptDeadlineUsesInjectedClock() {
        val clock = FakeClock(nowMillis = 5_000L)
        val policy = ReconnectPolicy(clock = clock)

        assertEquals(1000L, policy.onDisconnected())
        assertFalse(policy.isDue(), "attempt is scheduled 1000 ms out")

        clock.advance(999L)
        assertFalse(policy.isDue())

        clock.advance(1L)
        assertTrue(policy.isDue(), "attempt is due once the delay has elapsed")
    }

    @Test
    fun testSuccessfulOpenClearsScheduledAttempt() {
        val clock = FakeClock()
        val policy = ReconnectPolicy(clock = clock)

        policy.onDisconnected()
        clock.advance(1000L)
        assertTrue(policy.isDue())

        policy.onConnected()
        assertFalse(policy.isDue(), "a successful open clears the pending attempt")
    }

    @Test
    fun testCustomDelaysAreRespected() {
        val policy = ReconnectPolicy(
            clock = FakeClock(),
            initialDelayMillis = 500L,
            maxDelayMillis = 2000L,
        )

        assertEquals(500L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(1000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(2000L, policy.onDisconnected())
        policy.onAttemptFailed()
        assertEquals(2000L, policy.onDisconnected())
    }

    @Test
    fun testInvalidDelayArgumentsAreRejected() {
        assertFailsWith<IllegalArgumentException> {
            ReconnectPolicy(clock = FakeClock(), initialDelayMillis = 0L)
        }
        assertFailsWith<IllegalArgumentException> {
            ReconnectPolicy(clock = FakeClock(), initialDelayMillis = 2000L, maxDelayMillis = 1000L)
        }
    }
}