package dev.bluehouse.enablevolte

import android.os.Bundle
import android.telephony.AccessNetworkConstants
import android.telephony.CarrierConfigManager
import android.telephony.ims.ImsMmTelManager

/**
 * Carrier config keys written in addition to the plain toggles of [SubscriptionSettings]:
 * keys whose value depends on more than one setting, or that are written only when the
 * user has chosen to manage them.
 *
 * Pure: returns a map rather than a [Bundle], because Bundle does not work in JVM unit
 * tests. [putImsExtras] moves the result into a Bundle.
 *
 * A key that is absent here is left alone: the carrier's value (or an override still held
 * from earlier in this boot) stays in place.
 */
fun buildImsExtras(
    settings: SubscriptionSettings,
    sdk: Int,
): Map<String, Any> {
    val extras = linkedMapOf<String, Any>()

    // Item 5: make "Wi-Fi preferred" the default Wi-Fi calling mode. Only the default
    // changes; a mode the user picked in the SIM settings is stored in siminfo and wins.
    if (settings.voWiFiEnabled && settings.preferWifiCallingByDefault) {
        extras[CarrierConfigManager.KEY_CARRIER_DEFAULT_WFC_IMS_MODE_INT] = ImsMmTelManager.WIFI_MODE_WIFI_PREFERRED
        if (settings.voWiFiEnabledWhileRoaming) {
            extras[CarrierConfigManager.KEY_CARRIER_DEFAULT_WFC_IMS_ROAMING_MODE_INT] = ImsMmTelManager.WIFI_MODE_WIFI_PREFERRED
        }
    }

    // Item 2: USSD over IMS. Null writes nothing, so carriers whose own profile already
    // says IMS are not pushed back to CS. USSD_OVER_IMS_ONLY (3) is never written: it
    // removes the 3G/2G fallback.
    if (sdk >= SDK_S) {
        when (settings.ussdOverIms) {
            true -> {
                extras[CarrierConfigManager.KEY_CARRIER_USSD_METHOD_INT] = CarrierConfigManager.USSD_OVER_IMS_PREFERRED
                extras[CarrierConfigManager.ImsSs.KEY_NETWORK_INITIATED_USSD_OVER_IMS_SUPPORTED_BOOL] = true
            }
            false -> extras[CarrierConfigManager.KEY_CARRIER_USSD_METHOD_INT] = CarrierConfigManager.USSD_OVER_CS_PREFERRED
            null -> Unit
        }
    }

    // Item 3: SMS over IMS, retried over CS on failure. Same null rule as USSD.
    // pixel-ims-apn-tuner also writes carrier_supports_ims_sms_bool; CarrierConfigManager
    // has no such key (checked against compileSdk 36), so it is not written.
    if (sdk >= SDK_S) {
        when (settings.smsOverIms) {
            true -> {
                extras[CarrierConfigManager.ImsSms.KEY_SMS_OVER_IMS_SUPPORTED_BOOL] = true
                extras[CarrierConfigManager.ImsSms.KEY_SMS_CSFB_RETRY_ON_FAILURE_BOOL] = true
                extras[CarrierConfigManager.ImsSms.KEY_SMS_OVER_IMS_SUPPORTED_RATS_INT_ARRAY] =
                    if (settings.voWiFiEnabled) {
                        intArrayOf(
                            AccessNetworkConstants.AccessNetworkType.EUTRAN,
                            AccessNetworkConstants.AccessNetworkType.NGRAN,
                            AccessNetworkConstants.AccessNetworkType.IWLAN,
                        )
                    } else {
                        intArrayOf(AccessNetworkConstants.AccessNetworkType.EUTRAN, AccessNetworkConstants.AccessNetworkType.NGRAN)
                    }
            }
            false -> extras[CarrierConfigManager.ImsSms.KEY_SMS_OVER_IMS_SUPPORTED_BOOL] = false
            null -> Unit
        }
    }

    // Item 2, "Advanced VoLTE": each key only once the user has tapped its switch (null
    // writes nothing), and only from the Android version that has the constant.
    settings.voLteProvisioned?.let { extras[CarrierConfigManager.KEY_CARRIER_VOLTE_PROVISIONED_BOOL] = it }
    settings.voLteProvisioningNotRequired?.let {
        extras[CarrierConfigManager.KEY_CARRIER_VOLTE_PROVISIONING_REQUIRED_BOOL] = !it
    }
    if (sdk >= SDK_TIRAMISU) {
        settings.voLteWhileRoaming?.let { extras[CarrierConfigManager.ImsVoice.KEY_CARRIER_VOLTE_ROAMING_AVAILABLE_BOOL] = it }
    }
    // Like the default mode above: only with VoWiFi on, and only the default. A choice made
    // in the SIM settings is stored in siminfo and wins.
    if (sdk >= SDK_R && settings.voWiFiEnabled) {
        settings.voWifiOnByDefault?.let { extras[CarrierConfigManager.KEY_CARRIER_DEFAULT_WFC_IMS_ENABLED_BOOL] = it }
    }

    return extras
}

// Build.VERSION_CODES, spelled out so the pure code needs no Android class at runtime.
private const val SDK_R = 30
private const val SDK_S = 31
private const val SDK_TIRAMISU = 33

/** Copies the result of [buildImsExtras] into [bundle]. */
fun putImsExtras(
    bundle: Bundle,
    extras: Map<String, Any>,
) {
    for ((key, value) in extras) {
        when (value) {
            is Boolean -> bundle.putBoolean(key, value)
            is Int -> bundle.putInt(key, value)
            is IntArray -> bundle.putIntArray(key, value)
            is String -> bundle.putString(key, value)
            else -> error("unsupported carrier config value for $key: ${value.javaClass.name}")
        }
    }
}

/**
 * Whether every key in [expected] reads back with the same value from the live config.
 * [read] returns the live value or null when the key is missing.
 */
fun imsExtrasMatch(
    expected: Map<String, Any>,
    read: (String) -> Any?,
): Boolean =
    expected.all { (key, value) ->
        val actual = read(key)
        when (value) {
            is IntArray -> actual is IntArray && actual.sortedArray().contentEquals(value.sortedArray())
            else -> actual == value
        }
    }
