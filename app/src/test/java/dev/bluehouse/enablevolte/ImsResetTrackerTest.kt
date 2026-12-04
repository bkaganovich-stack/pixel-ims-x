package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImsResetTrackerTest {
    private val boot = 1_764_000_000L

    @Test
    fun storedValueFromThisBootIsUsed() {
        assertEquals(5_000L, storedResetForThisBoot(5_000, boot, boot))
    }

    @Test
    fun storedValueFromAnotherBootIsIgnored() {
        assertNull(storedResetForThisBoot(5_000, boot - 600, boot))
        assertNull(storedResetForThisBoot(5_000, boot + 600, boot))
    }

    @Test
    fun bootIdJitterOfAFewSecondsIsTolerated() {
        assertEquals(5_000L, storedResetForThisBoot(5_000, boot - BOOT_ID_TOLERANCE_S, boot))
        assertEquals(5_000L, storedResetForThisBoot(5_000, boot + BOOT_ID_TOLERANCE_S, boot))
        assertNull(storedResetForThisBoot(5_000, boot + BOOT_ID_TOLERANCE_S + 1, boot))
    }

    @Test
    fun nothingStored() {
        assertNull(storedResetForThisBoot(null, boot, boot))
        assertNull(storedResetForThisBoot(5_000, null, boot))
    }

    @Test
    fun afterRebootTheOldResetDoesNotDelayTheFirstOne() {
        // Saved at uptime 900 s in the previous boot; this boot is 30 s old.
        val stored = storedResetForThisBoot(900_000, boot - 3_600, boot)
        val state = ImsResetTracker.state(slot = 90, subId = 900, storedReset = stored)
        assertEquals(0, resetWaitMs(30_000, state))
    }

    @Test
    fun theLaterOfMemoryAndStoredWins() {
        ImsResetTracker.noteReset(slot = 91, elapsed = 10_000)
        assertEquals(12_000L, ImsResetTracker.state(91, 901, storedReset = 12_000).lastResetElapsed)
        assertEquals(10_000L, ImsResetTracker.state(91, 901, storedReset = 8_000).lastResetElapsed)
        assertEquals(10_000L, ImsResetTracker.state(91, 901, storedReset = null).lastResetElapsed)
    }

    @Test
    fun slotsAreIndependent() {
        ImsResetTracker.noteReset(slot = 92, elapsed = 50_000)
        ImsResetTracker.noteConfigWrite(subId = 902, elapsed = 50_000)
        val other = ImsResetTracker.state(slot = 93, subId = 903, storedReset = null)
        assertEquals(ImsResetState(null, null), other)
        assertEquals(0, resetWaitMs(50_100, other))
        assertEquals(2_100, resetWaitMs(50_100, ImsResetTracker.state(92, 902, null)))
    }

    @Test
    fun configWriteIsTrackedPerSubscription() {
        ImsResetTracker.noteConfigWrite(subId = 904, elapsed = 70_000)
        assertEquals(70_000L, ImsResetTracker.state(94, 904, null).lastConfigWriteElapsed)
        assertNull(ImsResetTracker.state(94, 905, null).lastConfigWriteElapsed)
    }
}
