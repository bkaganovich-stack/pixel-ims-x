package dev.bluehouse.enablevolte

import dev.bluehouse.enablevolte.CarrierConfigEcho.ECHO_WINDOW_MS
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarrierConfigEchoTest {
    private val write = 1_700_000_000_000L

    @Test
    fun `broadcast right after our write is an echo`() {
        assertTrue(CarrierConfigEcho.isOwnEcho(write, write))
        assertTrue(CarrierConfigEcho.isOwnEcho(write + 1, write))
        assertTrue(CarrierConfigEcho.isOwnEcho(write + ECHO_WINDOW_MS - 1, write))
    }

    @Test
    fun `broadcast after the window is a genuine reload`() {
        assertFalse(CarrierConfigEcho.isOwnEcho(write + ECHO_WINDOW_MS, write))
        assertFalse(CarrierConfigEcho.isOwnEcho(write + 60_000, write))
    }

    @Test
    fun `never written counts as a genuine reload`() {
        assertFalse(CarrierConfigEcho.isOwnEcho(write, 0))
    }

    @Test
    fun `write stamped in the future does not mute reloads`() {
        // The clock was set back after the write.
        assertFalse(CarrierConfigEcho.isOwnEcho(write - 1, write))
        assertFalse(CarrierConfigEcho.isOwnEcho(write - 3_600_000, write))
    }
}
