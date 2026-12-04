package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Test

class ImsResetGateTest {
    private val t0 = 1_000_000L

    @Test
    fun firstResetDoesNotWait() {
        assertEquals(0, resetWaitMs(t0, ImsResetState(null, null)))
    }

    @Test
    fun secondResetHalfASecondLaterWaitsTheRest() {
        assertEquals(1_700, resetWaitMs(t0 + 500, ImsResetState(t0, null)))
    }

    @Test
    fun burstOfRequestsEachWaitsForTheSameEdge() {
        val state = ImsResetState(t0, null)
        listOf(0L, 1L, 100L, 1_000L, 2_199L).forEach { dt ->
            assertEquals(MIN_IMS_RESET_INTERVAL_MS - dt, resetWaitMs(t0 + dt, state))
        }
    }

    @Test
    fun windowEdges() {
        val state = ImsResetState(t0, null)
        assertEquals(1, resetWaitMs(t0 + MIN_IMS_RESET_INTERVAL_MS - 1, state))
        assertEquals(0, resetWaitMs(t0 + MIN_IMS_RESET_INTERVAL_MS, state))
        assertEquals(0, resetWaitMs(t0 + MIN_IMS_RESET_INTERVAL_MS + 1, state))
    }

    @Test
    fun resetRightAfterAWriteWaitsForItToSettle() {
        assertEquals(200, resetWaitMs(t0 + 100, ImsResetState(null, t0)))
        assertEquals(0, resetWaitMs(t0 + CONFIG_SETTLE_MS, ImsResetState(null, t0)))
    }

    @Test
    fun bothRulesTakeTheLongerWait() {
        // Reset 2 s ago (200 ms left), write 50 ms ago (250 ms left).
        assertEquals(250, resetWaitMs(t0 + 2_000, ImsResetState(t0, t0 + 1_950)))
        // Reset 1 s ago (1200 left), write 50 ms ago (250 left).
        assertEquals(1_200, resetWaitMs(t0 + 1_000, ImsResetState(t0, t0 + 950)))
    }

    @Test
    fun theSettleWaitAloneIsNotAnIntervalWait() {
        // Auto-apply: reset ~40 ms after its own write, no earlier reset in this boot.
        val state = ImsResetState(null, t0)
        assertEquals(260, resetWaitMs(t0 + 40, state))
        assertEquals(0, resetWaitMs(t0 + 40, state.copy(lastConfigWriteElapsed = null)))
    }

    @Test
    fun neverNegative() {
        assertEquals(0, resetWaitMs(t0 + 60_000, ImsResetState(t0, t0)))
    }

    @Test
    fun timesFromTheFutureAreIgnored() {
        // A clock that went backwards, or a value left over from before a reboot.
        assertEquals(0, resetWaitMs(t0, ImsResetState(t0 + 10_000, null)))
        assertEquals(0, resetWaitMs(t0, ImsResetState(null, t0 + 10_000)))
        assertEquals(0, resetWaitMs(5_000, ImsResetState(t0, t0)))
    }

    @Test
    fun aFutureTimeDoesNotHideAValidOne() {
        assertEquals(1_700, resetWaitMs(t0 + 500, ImsResetState(t0, t0 + 10_000)))
    }

    @Test
    fun waitIsCappedAtTheInterval() {
        listOf(Long.MIN_VALUE + 1, -1L, 0L).forEach { last ->
            val wait = resetWaitMs(t0, ImsResetState(last, last))
            assert(wait in 0..MIN_IMS_RESET_INTERVAL_MS) { "wait $wait for last=$last" }
        }
    }
}
