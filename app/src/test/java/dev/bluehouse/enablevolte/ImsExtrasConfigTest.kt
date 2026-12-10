package dev.bluehouse.enablevolte

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SDK_P = 28
private const val SDK_Q = 29
private const val SDK_R = 30
private const val SDK_S = 31
private const val SDK_T = 33
private const val SDK_36 = 36

private const val VOLTE_PROVISIONED = "carrier_volte_provisioned_bool"
private const val VOLTE_PROVISIONING_REQUIRED = "carrier_volte_provisioning_required_bool"
private const val VOLTE_ROAMING = "imsvoice.carrier_volte_roaming_available_bool"
private const val WFC_ENABLED_DEFAULT = "carrier_default_wfc_ims_enabled_bool"
private val ADVANCED_VOLTE_KEYS = setOf(VOLTE_PROVISIONED, VOLTE_PROVISIONING_REQUIRED, VOLTE_ROAMING, WFC_ENABLED_DEFAULT)

private const val WFC_MODE = "carrier_default_wfc_ims_mode_int"
private const val WFC_ROAMING_MODE = "carrier_default_wfc_ims_roaming_mode_int"
private const val WIFI_PREFERRED = 2

private const val USSD_METHOD = "carrier_ussd_method_int"
private const val NI_USSD_OVER_IMS = "imsss.network_initiated_ussd_over_ims_supported_bool"
private const val USSD_OVER_CS_PREFERRED = 0
private const val USSD_OVER_IMS_PREFERRED = 1
private const val USSD_OVER_IMS_ONLY = 3

private const val SMS_OVER_IMS = "imssms.sms_over_ims_supported_bool"
private const val SMS_CSFB_RETRY = "imssms.sms_csfb_retry_on_failure_bool"
private const val SMS_RATS = "imssms.sms_over_ims_supported_rats_int_array"
private const val EUTRAN = 3
private const val IWLAN = 5
private const val NGRAN = 6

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

    // ── Item 2: USSD over IMS ────────────────────────────────────────────────

    @Test
    fun ussdNullWritesNothing() {
        val extras = buildImsExtras(baseSettings().copy(ussdOverIms = null), SDK_S)
        assertFalse(USSD_METHOD in extras)
        assertFalse(NI_USSD_OVER_IMS in extras)
    }

    @Test
    fun ussdTrueIsImsPreferredWithNetworkInitiated() {
        val extras = buildImsExtras(baseSettings().copy(ussdOverIms = true), SDK_S)
        assertEquals(USSD_OVER_IMS_PREFERRED, extras[USSD_METHOD])
        assertEquals(true, extras[NI_USSD_OVER_IMS])
    }

    @Test
    fun ussdFalseIsCsPreferred() {
        val extras = buildImsExtras(baseSettings().copy(ussdOverIms = false), SDK_S)
        assertEquals(USSD_OVER_CS_PREFERRED, extras[USSD_METHOD])
        assertFalse(NI_USSD_OVER_IMS in extras)
    }

    @Test
    fun ussdNeverImsOnly() {
        for (ussd in listOf(null, true, false)) {
            for (sdk in listOf(SDK_R, SDK_S, 36)) {
                val extras = buildImsExtras(baseSettings().copy(ussdOverIms = ussd, voWiFiEnabled = true), sdk)
                assertFalse("ussd=$ussd sdk=$sdk", extras[USSD_METHOD] == USSD_OVER_IMS_ONLY)
            }
        }
    }

    @Test
    fun ussdNotWrittenBeforeAndroid12() {
        for (ussd in listOf(true, false)) {
            val extras = buildImsExtras(baseSettings().copy(ussdOverIms = ussd), SDK_R)
            assertFalse(USSD_METHOD in extras)
            assertFalse(NI_USSD_OVER_IMS in extras)
        }
    }

    // ── Item 3: SMS over IMS ─────────────────────────────────────────────────

    @Test
    fun smsNullWritesNothing() {
        val extras = buildImsExtras(baseSettings().copy(smsOverIms = null, voWiFiEnabled = true), SDK_S)
        assertTrue(extras.keys.none { it.startsWith("imssms.") })
    }

    @Test
    fun smsTrueWithoutVoWifiIsLteAndNr() {
        val extras = buildImsExtras(baseSettings().copy(smsOverIms = true), SDK_S)
        assertEquals(true, extras[SMS_OVER_IMS])
        assertEquals(true, extras[SMS_CSFB_RETRY])
        assertArrayEquals(intArrayOf(EUTRAN, NGRAN), extras[SMS_RATS] as IntArray)
    }

    @Test
    fun smsTrueWithVoWifiAddsIwlan() {
        val extras = buildImsExtras(baseSettings().copy(smsOverIms = true, voWiFiEnabled = true), SDK_S)
        assertArrayEquals(intArrayOf(EUTRAN, NGRAN, IWLAN), extras[SMS_RATS] as IntArray)
    }

    @Test
    fun smsFalseOnlyTurnsSmsOverImsOff() {
        val extras = buildImsExtras(baseSettings().copy(smsOverIms = false, voWiFiEnabled = true), SDK_S)
        assertEquals(false, extras[SMS_OVER_IMS])
        assertFalse(SMS_CSFB_RETRY in extras)
        assertFalse(SMS_RATS in extras)
    }

    @Test
    fun smsNotWrittenBeforeAndroid12() {
        val extras = buildImsExtras(baseSettings().copy(smsOverIms = true), SDK_R)
        assertTrue(extras.keys.none { it.startsWith("imssms.") })
    }

    // ── Item 2: Advanced VoLTE ───────────────────────────────────────────────

    @Test
    fun advancedVoLteUnmanagedWritesNothing() {
        for (sdk in listOf(SDK_P, SDK_R, SDK_S, SDK_T, SDK_36)) {
            val extras = buildImsExtras(baseSettings().copy(voWiFiEnabled = true), sdk)
            assertTrue(extras.keys.intersect(ADVANCED_VOLTE_KEYS).isEmpty())
        }
    }

    @Test
    fun provisionedWritesItsValue() {
        assertEquals(true, buildImsExtras(baseSettings().copy(voLteProvisioned = true), SDK_P)[VOLTE_PROVISIONED])
        assertEquals(false, buildImsExtras(baseSettings().copy(voLteProvisioned = false), SDK_P)[VOLTE_PROVISIONED])
    }

    @Test
    fun provisioningNotRequiredIsInverted() {
        assertEquals(false, buildImsExtras(baseSettings().copy(voLteProvisioningNotRequired = true), SDK_P)[VOLTE_PROVISIONING_REQUIRED])
        assertEquals(true, buildImsExtras(baseSettings().copy(voLteProvisioningNotRequired = false), SDK_P)[VOLTE_PROVISIONING_REQUIRED])
    }

    @Test
    fun volteWhileRoamingOnlyFromAndroid13() {
        assertFalse(VOLTE_ROAMING in buildImsExtras(baseSettings().copy(voLteWhileRoaming = true), SDK_S))
        assertEquals(true, buildImsExtras(baseSettings().copy(voLteWhileRoaming = true), SDK_T)[VOLTE_ROAMING])
        assertEquals(false, buildImsExtras(baseSettings().copy(voLteWhileRoaming = false), SDK_36)[VOLTE_ROAMING])
    }

    @Test
    fun vowifiOnByDefaultOnlyFromAndroid11AndWithVoWifi() {
        val on = baseSettings().copy(voWifiOnByDefault = true)
        assertFalse(WFC_ENABLED_DEFAULT in buildImsExtras(on.copy(voWiFiEnabled = true), SDK_Q))
        assertFalse(WFC_ENABLED_DEFAULT in buildImsExtras(on.copy(voWiFiEnabled = false), SDK_36))
        assertEquals(true, buildImsExtras(on.copy(voWiFiEnabled = true), SDK_R)[WFC_ENABLED_DEFAULT])
        assertEquals(
            false,
            buildImsExtras(baseSettings().copy(voWiFiEnabled = true, voWifiOnByDefault = false), SDK_36)[WFC_ENABLED_DEFAULT],
        )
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
