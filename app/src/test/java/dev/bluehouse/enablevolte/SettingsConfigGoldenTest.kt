package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Golden test: what applyAllSettings writes for typical settings, spelled out key by key as
 * 2.3.3 wrote it. A change here changes what every existing user gets on the next apply, so
 * it must be deliberate (docs/plans/2026-12-09-upstream-scan-port.md, invariant 1).
 */
class SettingsConfigGoldenTest {
    private val sdk36 = 36
    private val sdk28 = 28

    /** Settings as SettingsRepository loads them for a slot nobody has touched. */
    private val defaults =
        SubscriptionSettings(
            voLTEEnabled = false,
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

    /** 2.3.3 output for [defaults] on Android 16 (SDK 36). */
    private val defaultsOn36: Map<String, Any> =
        linkedMapOf(
            "carrier_volte_available_bool" to false,
            "carrier_wfc_ims_available_bool" to false,
            "carrier_default_wfc_ims_roaming_enabled_bool" to false,
            "carrier_vt_available_bool" to false,
            "carrier_wfc_supports_wifi_only_bool" to false,
            "show_wifi_calling_icon_in_status_bar_bool" to false,
            "allow_adding_apns_bool" to false,
            "support_ss_over_cdma_bool" to false,
            "wfc_spn_format_idx_int" to 0,
            "vonr_enabled_bool" to false,
            "vonr_setting_visibility_bool" to false,
            "carrier_nr_availabilities_int_array" to intArrayOf(1),
            "carrier_cross_sim_ims_available_bool" to false,
            "enable_cross_sim_calling_on_opportunistic_data_bool" to false,
            "show_ims_registration_status_bool" to false,
            "editable_wfc_mode_bool" to false,
            "editable_wfc_roaming_mode_bool" to false,
            "always_show_data_rat_icon_bool" to false,
            "show_4g_for_lte_data_icon_bool" to false,
            "hide_lte_plus_data_icon_bool" to false,
            "carrier_supports_ss_over_ut_bool" to false,
            "editable_enhanced_4g_lte_bool" to false,
            "enhanced_4g_lte_on_by_default_bool" to false,
            "hide_enhanced_4g_lte_bool" to true,
        )

    private fun normalized(config: Map<String, Any>): Map<String, Any> =
        config.mapValues { (_, value) -> if (value is IntArray) value.toList() else value }

    private fun assertWrites(
        expected: Map<String, Any>,
        settings: SubscriptionSettings,
        sdk: Int,
    ) = assertEquals(normalized(expected), normalized(buildSettingsConfig(settings, sdk)))

    @Test
    fun untouchedSlot() = assertWrites(defaultsOn36, defaults, sdk36)

    @Test
    fun voLteOnly() =
        assertWrites(
            defaultsOn36 + mapOf("carrier_volte_available_bool" to true),
            defaults.copy(voLTEEnabled = true),
            sdk36,
        )

    @Test
    fun voLteAndVoWifi() =
        assertWrites(
            defaultsOn36 +
                mapOf(
                    "carrier_volte_available_bool" to true,
                    "carrier_wfc_ims_available_bool" to true,
                    // preferWifiCallingByDefault is on by default: Wi-Fi preferred (2).
                    "carrier_default_wfc_ims_mode_int" to 2,
                ),
            defaults.copy(voLTEEnabled = true, voWiFiEnabled = true),
            sdk36,
        )

    @Test
    fun voLteVoWifiVoNrAndSa() =
        assertWrites(
            defaultsOn36 +
                mapOf(
                    "carrier_volte_available_bool" to true,
                    "carrier_wfc_ims_available_bool" to true,
                    "carrier_default_wfc_ims_mode_int" to 2,
                    "vonr_enabled_bool" to true,
                    "vonr_setting_visibility_bool" to true,
                    "carrier_nr_availabilities_int_array" to intArrayOf(1, 2),
                ),
            defaults.copy(voLTEEnabled = true, voWiFiEnabled = true, voNREnabled = true, nrSAEnabled = true),
            sdk36,
        )

    @Test
    fun oldestSupportedAndroidWritesOnlyTheBaseKeys() =
        assertWrites(
            linkedMapOf(
                "carrier_volte_available_bool" to true,
                "carrier_wfc_ims_available_bool" to false,
                "carrier_default_wfc_ims_roaming_enabled_bool" to false,
                "carrier_vt_available_bool" to false,
                "carrier_wfc_supports_wifi_only_bool" to false,
                "show_wifi_calling_icon_in_status_bar_bool" to false,
                "allow_adding_apns_bool" to false,
                "support_ss_over_cdma_bool" to false,
                "wfc_spn_format_idx_int" to 0,
            ),
            defaults.copy(voLTEEnabled = true),
            sdk28,
        )

    @Test
    fun userAgentOnlyWhenSet() {
        val config = buildSettingsConfig(defaults.copy(userAgent = "UA/1"), sdk36)
        assertEquals("UA/1", config["ims.ims_user_agent_string"])
    }

    /**
     * Invariant 2 of docs/plans/2026-12-09-upstream-scan-port.md, for the app's own writes
     * while item E is on hold: nothing applyAllSettings writes is an emergency call key.
     * Covers every switch on and off, every USSD/SMS choice and Android 28 to 36. A key added
     * by a later item that trips this needs the owner's decision first.
     */
    @Test
    fun appNeverWritesAnEmergencyKey() {
        val allOn =
            defaults.copy(
                voLTEEnabled = true,
                persistentVoLTE = true,
                voNREnabled = true,
                nrSAEnabled = true,
                crossSIMEnabled = true,
                voWiFiEnabled = true,
                voWiFiEnabledWhileRoaming = true,
                showIMSinSIMInfo = true,
                allowAddingAPNs = true,
                showVoWifiMode = true,
                showVoWifiRoamingMode = true,
                wfcSpnFormatIndex = 1,
                showVoWifiIcon = true,
                alwaysDataRATIcon = true,
                supportWfcWifiOnly = true,
                vtEnabled = true,
                ssOverUtEnabled = true,
                ssOverCDMAEnabled = true,
                show4GForLteEnabled = true,
                hideEnhancedDataIconEnabled = true,
                is4GPlusEnabled = true,
                userAgent = "UA/1",
            )
        val choices = listOf(true, false, null)
        for (base in listOf(defaults, allOn, allOn.copy(voWiFiEnabled = false), allOn.copy(preferWifiCallingByDefault = false))) {
            for (ussd in choices) {
                for (sms in choices) {
                    for (sdk in 28..36) {
                        for (advanced in choices) {
                            val settings =
                                base.copy(
                                    ussdOverIms = ussd,
                                    smsOverIms = sms,
                                    voLteProvisioned = advanced,
                                    voLteProvisioningNotRequired = advanced,
                                    voLteWhileRoaming = advanced,
                                    voWifiOnByDefault = advanced,
                                )
                            buildSettingsConfig(settings, sdk).keys.forEach {
                                assertFalse("$it (sdk $sdk)", looksLikeEmergencyKey(it))
                            }
                        }
                    }
                }
            }
        }
    }

    /** The rule item E used (EmergencyKeys.kt in 8b5810a), kept here for the test only. */
    private fun looksLikeEmergencyKey(key: String): Boolean {
        val name = key.lowercase()
        if (name.startsWith("imsemergency.") || name.startsWith("gps.")) return true
        val words = setOf("emergency", "ecbm", "ecm", "e911", "t911", "esos", "sos", "psap")
        return name.split('.', '_').any { it in words }
    }
}
