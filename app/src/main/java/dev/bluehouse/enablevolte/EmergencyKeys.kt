package dev.bluehouse.enablevolte

import java.util.Locale

/**
 * Carrier config keys that affect emergency calls. The app never writes them, on any path:
 * not from a switch, auto-apply, an imported file or Expert mode
 * (docs/plans/2026-12-09-upstream-scan-port.md, item E). Emergency calling is the phone's
 * most important function, and its settings stay as the carrier and Android set them.
 *
 * The rule is deliberately broad: a key that is blocked by mistake only means it cannot be
 * changed here, while a missed key could break an emergency call.
 */

/** Whole groups of keys: every key under the prefix. */
private val EMERGENCY_KEY_PREFIXES =
    listOf(
        // CarrierConfigManager.ImsEmergency: emergency calls over IMS.
        "imsemergency.",
        // CarrierConfigManager.Gps: SUPL and positioning settings, which Android uses to
        // locate an emergency caller (supl_es, es_extension_sec, gps_lock, nfw_proxy_apps,
        // enable_ni_supl_message_injection_bool, ...). The app has no use for any of them.
        "gps.",
    )

/** Words that mark a key as an emergency key when they are a whole part of its name. */
private val EMERGENCY_WORDS = setOf("emergency", "ecbm", "ecm", "e911", "t911", "esos", "sos", "psap")

/**
 * Keys that affect emergency calls without saying so in their name. Collected from every
 * CarrierConfigManager constant in compileSdk 36; when in doubt a key is in.
 */
val EMERGENCY_RELATED_KEYS: Set<String> =
    setOf(
        // False: the SIM network-unlock screen cannot be dismissed, so no emergency call
        // can be placed while the SIM is network-locked.
        "sim_network_unlock_allow_dismiss_bool",
        // Hides the SIM network-lock screen; it decides what the user sees instead of
        // the emergency-call entry point on that screen.
        "ignore_sim_network_locked_events_bool",
        // Which SIM's emergency number list (ECC list) decides whether a dialed number is
        // treated as an emergency number.
        "use_only_dialed_sim_ecc_list_bool",
        // Timer for behaviour during an emergency call with neither IMS nor cellular
        // service, when satellite takes over.
        "satellite_connection_hysteresis_sec_int",
        // Per-PLMN satellite settings; holds the key that picks how an emergency call is
        // handled over satellite. Not in compileSdk 36; blocked in case a later Android adds it.
        "satellite_configs_per_plmn_bundle",
        // Location (PIDF-LO) sent in SIP REGISTER and INVITE: how the emergency call
        // centre learns where the caller is.
        "ims.geolocation_pidf_in_sip_register_support_int_array",
        "ims.geolocation_pidf_in_sip_invite_support_int_array",
        // Short codes that need a PIDF location in the INVITE: emergency short codes over
        // Wi-Fi calling.
        "imswfc.pidf_short_code_string_array",
        // Shows the privacy policy for the emergency (E911) address used by Wi-Fi calling.
        "show_wfc_location_privacy_policy_bool",
    )

/** Whether [key] is a carrier config key that affects emergency calls. */
fun isEmergencyKey(key: String): Boolean {
    val name = key.lowercase(Locale.ROOT)
    if (EMERGENCY_KEY_PREFIXES.any { name.startsWith(it) }) return true
    if (name.split('.', '_').any { it in EMERGENCY_WORDS }) return true
    return name in EMERGENCY_RELATED_KEYS
}

/**
 * The first emergency key in [values], looking inside nested bundles too, or null. A nested
 * bundle is passed in as a Map ([BaseBundle.toNestedMap]); its keys are reported as
 * "outer/inner".
 */
fun findEmergencyKey(values: Map<String, Any?>): String? {
    for ((key, value) in values) {
        if (isEmergencyKey(key)) return key
        if (value is Map<*, *>) {
            @Suppress("UNCHECKED_CAST")
            val inner = findEmergencyKey(value as Map<String, Any?>)
            if (inner != null) return "$key/$inner"
        }
    }
    return null
}

/** The error a refused write reports, in the log and in the toast. */
fun emergencyRefusal(key: String): String = "refused: emergency call setting $key"
