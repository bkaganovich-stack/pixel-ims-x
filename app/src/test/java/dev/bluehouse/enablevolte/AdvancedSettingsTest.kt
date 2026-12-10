package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedSettingsTest {
    @Test
    fun sevenTapsShowTheSettings() {
        val counter = AdvancedTapCounter()
        val results = (1..7).map { counter.tap(alreadyShown = false) }
        assertEquals(
            listOf(
                AdvancedTap.Counting,
                AdvancedTap.Counting,
                AdvancedTap.Remaining(4),
                AdvancedTap.Remaining(3),
                AdvancedTap.Remaining(2),
                AdvancedTap.Remaining(1),
                AdvancedTap.Shown,
            ),
            results,
        )
    }

    @Test
    fun tapsWhenAlreadyShownOnlySaySo() {
        val counter = AdvancedTapCounter()
        repeat(10) { assertEquals(AdvancedTap.AlreadyShown, counter.tap(alreadyShown = true)) }
    }

    @Test
    fun afterHidingItTakesSevenTapsAgain() {
        val counter = AdvancedTapCounter()
        repeat(6) { counter.tap(alreadyShown = false) }
        assertEquals(AdvancedTap.Shown, counter.tap(alreadyShown = false))
        repeat(6) { assertTrue(counter.tap(alreadyShown = false) != AdvancedTap.Shown) }
        assertEquals(AdvancedTap.Shown, counter.tap(alreadyShown = false))
    }

    @Test
    fun managedOnlyWhenAFieldIsSet() {
        val base = baseSettings()
        assertFalse(hasManagedAdvanced(null))
        assertFalse(hasManagedAdvanced(base))
        assertFalse(hasManagedAdvanced(base.copy(ussdOverIms = true, smsOverIms = false)))
        assertTrue(hasManagedAdvanced(base.copy(voLteProvisioned = false)))
        assertTrue(hasManagedAdvanced(base.copy(voLteProvisioningNotRequired = true)))
        assertTrue(hasManagedAdvanced(base.copy(voLteWhileRoaming = false)))
        assertTrue(hasManagedAdvanced(base.copy(voWifiOnByDefault = true)))
    }
}
