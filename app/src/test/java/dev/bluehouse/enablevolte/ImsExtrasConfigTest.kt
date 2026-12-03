package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SDK_S = 31
private const val SDK_R = 30

private const val WFC_MODE = "carrier_default_wfc_ims_mode_int"
private const val WFC_ROAMING_MODE = "carrier_default_wfc_ims_roaming_mode_int"
private const val WIFI_PREFERRED = 2

fun baseSettings() =
    SubscriptionSettings(
        voLTEEnabled = true,
        voNREnabled = false,
        nrSAEnabled = false,
        crossSIMEnabled = false,
        voWiFiEnabled = false,
        voWiFiEnabledWhileRoaming = false,
        showIMSinSIMInfo = false,
        allowAddingAPNs = false,
        showVoWifiMode = false,
        showVoWifiRoamingMode = false,
        wfcSpnFormatIndex = 0,
        showVoWifiIcon = false,
        alwaysDataRATIcon = false,
        supportWfcWifiOnly = false,
        vtEnabled = false,
        ssOverUtEnabled = false,
        ssOverCDMAEnabled = false,
        show4GForLteEnabled = false,
        hideEnhancedDataIconEnabled = false,
        is4GPlusEnabled = false,
        userAgent = "",
    )

class ImsExtrasConfigTest {
    // ── Item 5: default Wi-Fi calling mode ───────────────────────────────────

    @Test
    fun noWfcModeWithoutVoWifi() {
        val extras = buildImsExtras(baseSettings().copy(voWiFiEnabledWhileRoaming = true), SDK_S)
        assertFalse(WFC_MODE in extras)
        assertFalse(WFC_ROAMING_MODE in extras)
    }

    @Test
    fun wfcModeWithVoWifi() {
        val extras = buildImsExtras(baseSettings().copy(voWiFiEnabled = true), SDK_S)
        assertEquals(WIFI_PREFERRED, extras[WFC_MODE])
        assertFalse(WFC_ROAMING_MODE in extras)
    }

    @Test
    fun roamingModeOnlyWithVoWifiWhileRoaming() {
        val extras = buildImsExtras(baseSettings().copy(voWiFiEnabled = true, voWiFiEnabledWhileRoaming = true), SDK_R)
        assertEquals(WIFI_PREFERRED, extras[WFC_MODE])
        assertEquals(WIFI_PREFERRED, extras[WFC_ROAMING_MODE])
    }

    @Test
    fun noWfcModeWhenPreferenceOff() {
        val settings = baseSettings().copy(voWiFiEnabled = true, voWiFiEnabledWhileRoaming = true, preferWifiCallingByDefault = false)
        assertTrue(buildImsExtras(settings, SDK_S).isEmpty())
    }

    // ── Matching against the live config ─────────────────────────────────────

    @Test
    fun matchComparesValuesAndArraysIgnoringOrder() {
        val expected = mapOf<String, Any>("a" to 1, "b" to true, "c" to intArrayOf(3, 6))
        val live = mapOf<String, Any?>("a" to 1, "b" to true, "c" to intArrayOf(6, 3))
        assertTrue(imsExtrasMatch(expected) { live[it] })
    }

    @Test
    fun mismatchOrMissingKeyFails() {
        val expected = mapOf<String, Any>("a" to 1, "c" to intArrayOf(3, 6))
        assertFalse(imsExtrasMatch(expected) { mapOf("a" to 0, "c" to intArrayOf(3, 6))[it] })
        assertFalse(imsExtrasMatch(expected) { mapOf("a" to 1)[it] })
    }

    @Test
    fun emptyExpectationAlwaysMatches() {
        assertTrue(imsExtrasMatch(emptyMap()) { null })
    }
}
