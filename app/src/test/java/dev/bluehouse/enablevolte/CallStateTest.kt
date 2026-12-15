package dev.bluehouse.enablevolte

import androidx.work.WorkInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallStateTest {
    private val boot = 1_765_000_000L

    @Test
    fun onlyACallDefers() {
        assertEquals(InCallDecision.DEFER, inCallDecision(CallCheck.IN_CALL))
        assertEquals(InCallDecision.PROCEED, inCallDecision(CallCheck.IDLE))
    }

    @Test
    fun unreadableStateProceedsAsBefore() {
        assertEquals(InCallDecision.PROCEED, inCallDecision(CallCheck.UNKNOWN))
    }

    @Test
    fun aCallOnAnySimCounts() {
        assertEquals(CallCheck.IN_CALL, combineCallStates(listOf(0, 2)))
        assertEquals(CallCheck.IN_CALL, combineCallStates(listOf(1, 0)))
        assertEquals(CallCheck.IN_CALL, combineCallStates(listOf(null, 2)))
    }

    @Test
    fun idleOnlyIfEverySimSaysSo() {
        assertEquals(CallCheck.IDLE, combineCallStates(listOf(0, 0)))
        assertEquals(CallCheck.UNKNOWN, combineCallStates(listOf(0, null)))
        assertEquals(CallCheck.UNKNOWN, combineCallStates(emptyList()))
    }

    @Test
    fun emergencyCallbackModeCountsAsACall() {
        assertEquals(CallCheck.IN_CALL, withEmergencyCallback(CallCheck.IDLE, listOf(false, true)))
        assertEquals(CallCheck.IN_CALL, withEmergencyCallback(CallCheck.UNKNOWN, listOf(null, true)))
        assertEquals(CallCheck.IDLE, withEmergencyCallback(CallCheck.IDLE, listOf(false, null)))
        assertEquals(CallCheck.IDLE, withEmergencyCallback(CallCheck.IDLE, emptyList()))
        assertEquals(CallCheck.UNKNOWN, withEmergencyCallback(CallCheck.UNKNOWN, listOf(false)))
    }

    @Test
    fun oneLogLinePerWait() {
        val (first, firstLog) = nextCallWait(null, 1_000, boot)
        assertEquals(CallWaitLog.STARTED, firstLog)
        val (second, secondLog) = nextCallWait(first, 61_000, boot)
        assertEquals(CallWaitLog.NONE, secondLog)
        assertEquals(first, second)
    }

    @Test
    fun oneMoreLineAfterTwoHours() {
        val (first, _) = nextCallWait(null, 1_000, boot)
        assertEquals(CallWaitLog.NONE, nextCallWait(first, 1_000 + LONG_CALL_WAIT_MS, boot).second)
        val (long, log) = nextCallWait(first, 1_001 + LONG_CALL_WAIT_MS, boot)
        assertEquals(CallWaitLog.LONG, log)
        assertEquals(CallWaitLog.NONE, nextCallWait(long, 60_000 + LONG_CALL_WAIT_MS, boot).second)
    }

    @Test
    fun aWaitFromAnotherBootStartsOver() {
        val old = CallWait(sinceElapsed = 500, bootId = boot - 3_600, longWaitLogged = true)
        assertEquals(CallWait(1_000, boot) to CallWaitLog.STARTED, nextCallWait(old, 1_000, boot))
        // elapsedRealtime only moves forward, so a later time cannot be from this boot.
        assertEquals(CallWaitLog.STARTED, nextCallWait(CallWait(5_000, boot), 1_000, boot).second)
    }

    @Test
    fun pendingRestartsOfThisBootOnly() {
        assertEquals(listOf(0, 1), pendingRestartSlots(mapOf(1 to boot, 0 to boot + 1), boot))
        assertEquals(listOf(1), pendingRestartSlots(mapOf(0 to boot - 3_600, 1 to boot), boot))
        assertEquals(emptyList<Int>(), pendingRestartSlots(emptyMap(), boot))
    }

    @Test
    fun theRunningCheckQueuesItsSuccessor() {
        assertTrue(AutoApplyWorker.needsNewCheck(emptyList()))
        assertTrue(AutoApplyWorker.needsNewCheck(listOf(WorkInfo.State.SUCCEEDED, WorkInfo.State.RUNNING)))
        assertFalse(AutoApplyWorker.needsNewCheck(listOf(WorkInfo.State.ENQUEUED)))
        assertFalse(AutoApplyWorker.needsNewCheck(listOf(WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)))
    }
}
