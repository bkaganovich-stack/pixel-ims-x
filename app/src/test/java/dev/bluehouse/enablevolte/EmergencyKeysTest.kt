package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmergencyKeysTest {
    /** Every CarrierConfigManager.ImsEmergency key in compileSdk 36. */
    private val imsEmergencyKeys =
        listOf(
            "imsemergency.retry_emergency_on_ims_pdn_bool",
            "imsemergency.emergency_callback_mode_supported_bool",
            "imsemergency.emergency_qos_precondition_supported_bool",
            "imsemergency.emergency_over_ims_supported_rats_int_array",
            "imsemergency.emergency_registration_timer_millis_int",
            "imsemergency.refresh_geolocation_timeout_millis_int",
            "imsemergency.emergency_over_ims_supported_3gpp_network_types_int_array",
            "imsemergency.emergency_over_ims_roaming_supported_3gpp_network_types_int_array",
            "imsemergency.emergency_over_cs_supported_access_network_types_int_array",
            "imsemergency.emergency_over_cs_roaming_supported_access_network_types_int_array",
            "imsemergency.emergency_domain_preference_int_array",
            "imsemergency.emergency_domain_preference_roaming_int_array",
            "imsemergency.prefer_ims_emergency_when_voice_calls_on_cs_bool",
            "imsemergency.emergency_vowifi_requires_condition_int",
            "imsemergency.maximum_number_of_emergency_tries_over_vowifi_int",
            "imsemergency.emergency_scan_timer_sec_int",
            "imsemergency.maximum_cellular_search_timer_sec_int",
            "imsemergency.emergency_network_scan_type_int",
            "imsemergency.emergency_call_setup_timer_on_current_network_sec_int",
            "imsemergency.emergency_requires_ims_registration_bool",
            "imsemergency.emergency_lte_preferred_after_nr_failed_bool",
            "imsemergency.emergency_cdma_preferred_numbers_string_array",
            "imsemergency.emergency_requires_volte_enabled_bool",
            "imsemergency.cross_stack_redial_timer_sec_int",
            "imsemergency.quick_cross_stack_redial_timer_sec_int",
            "imsemergency.start_quick_cross_stack_redial_timer_when_registered_bool",
            "imsemergency.scan_limited_service_after_volte_failure_bool",
            "imsemergency.ims_reasoninfo_code_to_retry_emergency_int_array",
        )

    /** Keys outside ImsEmergency that the word rule must catch (compileSdk 36). */
    private val wordRuleKeys =
        listOf(
            "imswfc.emergency_call_over_emergency_pdn_bool",
            "support_emergency_sms_over_ims_bool",
            "carrier_use_ims_first_for_emergency_bool",
            "config_wifi_disable_in_ecbm",
            "wfc_emergency_address_carrier_app_string",
            "allow_non_emergency_calls_in_ecm_bool",
            "emergency_sms_mode_timer_ms_int",
            "emergency_number_prefix_string_array",
            "satellite_sos_max_datagram_size_bytes_int",
            "emergency_call_to_satellite_t911_handover_timeout_millis_int",
            "satellite_esos_supported_bool",
            "satellite_roaming_esos_inactivity_timeout_sec_int",
        )

    /** Keys the app writes (see SettingsConfig.kt and ImsExtrasConfig.kt) and other ordinary ones. */
    private val ordinaryKeys =
        listOf(
            "carrier_volte_available_bool",
            "carrier_wfc_ims_available_bool",
            "carrier_vt_available_bool",
            "vonr_enabled_bool",
            "carrier_nr_availabilities_int_array",
            "carrier_cross_sim_ims_available_bool",
            "carrier_ussd_method_int",
            "imssms.sms_over_ims_supported_bool",
            "imsss.network_initiated_ussd_over_ims_supported_bool",
            "ims.ims_user_agent_string",
        )

    @Test
    fun everyImsEmergencyKeyIsBlocked() = imsEmergencyKeys.forEach { assertTrue(it, isEmergencyKey(it)) }

    @Test
    fun wordRuleCatchesKeysOutsideImsEmergency() = wordRuleKeys.forEach { assertTrue(it, isEmergencyKey(it)) }

    @Test
    fun everyListedKeyIsBlocked() = EMERGENCY_RELATED_KEYS.forEach { assertTrue(it, isEmergencyKey(it)) }

    @Test
    fun gpsKeysAreBlocked() {
        assertTrue(isEmergencyKey("gps.supl_es"))
        assertTrue(isEmergencyKey("gps.es_extension_sec"))
    }

    @Test
    fun eachWordInAnyPartAndCase() {
        for (word in listOf("emergency", "ecbm", "ecm", "e911", "t911", "esos", "sos", "psap")) {
            assertTrue(word, isEmergencyKey("${word}_first_bool"))
            assertTrue(word, isEmergencyKey("middle_${word.uppercase()}_int"))
            assertTrue(word, isEmergencyKey("section.last_$word"))
        }
    }

    @Test
    fun ordinaryKeysAreAllowed() = ordinaryKeys.forEach { assertFalse(it, isEmergencyKey(it)) }

    @Test
    fun wordsInsideOtherWordsDoNotCount() {
        assertFalse(isEmergencyKey("carrier_soss_bool"))
        assertFalse(isEmergencyKey("isos_value_int"))
        assertFalse(isEmergencyKey("recmode_int"))
        assertFalse(isEmergencyKey("emergencyless_bool"))
    }

    @Test
    fun bundleWithOneEmergencyKeyIsRefused() {
        val values = mapOf("carrier_volte_available_bool" to true, "imsemergency.emergency_scan_timer_sec_int" to 5)
        assertEquals("imsemergency.emergency_scan_timer_sec_int", findEmergencyKey(values))
    }

    @Test
    fun bundleWithoutEmergencyKeysPasses() {
        val values = ordinaryKeys.associateWith { true as Any? }
        assertNull(findEmergencyKey(values))
    }

    @Test
    fun emptyBundlePasses() = assertNull(findEmergencyKey(emptyMap()))

    @Test
    fun nestedOnSecondLevel() {
        val values = mapOf("outer_bundle" to mapOf("satellite_esos_supported_bool" to true))
        assertEquals("outer_bundle/satellite_esos_supported_bool", findEmergencyKey(values))
    }

    @Test
    fun nestedOnThirdLevel() {
        val values =
            mapOf(
                "carrier_volte_available_bool" to true,
                "a_bundle" to mapOf("b_bundle" to mapOf("emergency_sms_mode_timer_ms_int" to 1)),
            )
        assertEquals("a_bundle/b_bundle/emergency_sms_mode_timer_ms_int", findEmergencyKey(values))
    }

    @Test
    fun refusalMessage() =
        assertEquals("refused: emergency call setting gps.supl_es", emergencyRefusal("gps.supl_es"))
}
