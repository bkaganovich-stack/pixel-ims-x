package dev.bluehouse.enablevolte

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoApplyNotifierTest {
    private val boot = 1_764_800_000L

    @Test
    fun `first attempts after boot stay quiet`() {
        assertFalse(shouldNotifyFailure(runAttempt = 0, bootId = boot, notifiedBootId = 0))
        assertFalse(shouldNotifyFailure(runAttempt = FAILURE_NOTIFY_MIN_ATTEMPT - 1, bootId = boot, notifiedBootId = 0))
    }

    @Test
    fun `a failure that persists notifies once`() {
        assertTrue(shouldNotifyFailure(runAttempt = FAILURE_NOTIFY_MIN_ATTEMPT, bootId = boot, notifiedBootId = 0))
    }

    @Test
    fun `no second notification in the same boot`() {
        assertFalse(shouldNotifyFailure(runAttempt = 7, bootId = boot, notifiedBootId = boot))
    }

    @Test
    fun `the next boot may notify again`() {
        assertTrue(shouldNotifyFailure(runAttempt = 5, bootId = boot + 3600, notifiedBootId = boot))
    }
}
