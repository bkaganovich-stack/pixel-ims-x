package dev.bluehouse.enablevolte

import android.telephony.CarrierConfigManager

/** The IMS User-Agent key; CarrierConfigManager has no public constant for it. */
const val KEY_IMS_USER_AGENT_STRING = "ims.ims_user_agent_string"

/**
 * Every carrier config key and value [SubscriptionModer.applyAllSettings] writes for
 * [settings] on Android [sdk], in one map.
 *
 * Pure, like [buildImsExtras]: a map instead of a Bundle so JVM tests can check it, and
 * SDK levels spelled out so it needs no Android class at runtime. [putImsExtras] moves the
 * result into a Bundle.
 */
fun buildSettingsConfig(
    settings: SubscriptionSettings,
    sdk: Int,
): Map<String, Any> {
    val config = linkedMapOf<String, Any>()

    config[CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL] = settings.voLTEEnabled
    config[CarrierConfigManager.KEY_CARRIER_WFC_IMS_AVAILABLE_BOOL] = settings.voWiFiEnabled
    config[CarrierConfigManager.KEY_CARRIER_DEFAULT_WFC_IMS_ROAMING_ENABLED_BOOL] = settings.voWiFiEnabledWhileRoaming
    config[CarrierConfigManager.KEY_CARRIER_VT_AVAILABLE_BOOL] = settings.vtEnabled
    config[CarrierConfigManager.KEY_CARRIER_WFC_SUPPORTS_WIFI_ONLY_BOOL] = settings.supportWfcWifiOnly
    config[CarrierConfigManager.KEY_SHOW_WIFI_CALLING_ICON_IN_STATUS_BAR_BOOL] = settings.showVoWifiIcon
    config[CarrierConfigManager.KEY_ALLOW_ADDING_APNS_BOOL] = settings.allowAddingAPNs
    config[CarrierConfigManager.KEY_SUPPORT_SS_OVER_CDMA_BOOL] = settings.ssOverCDMAEnabled
    config[CarrierConfigManager.KEY_WFC_SPN_FORMAT_IDX_INT] = settings.wfcSpnFormatIndex

    if (settings.userAgent.isNotBlank()) {
        config[KEY_IMS_USER_AGENT_STRING] = settings.userAgent
    }

    config.putAll(buildImsExtras(settings, sdk))

    if (sdk >= SDK_UPSIDE_DOWN_CAKE) {
        config[CarrierConfigManager.KEY_VONR_ENABLED_BOOL] = settings.voNREnabled
        config[CarrierConfigManager.KEY_VONR_SETTING_VISIBILITY_BOOL] = settings.voNREnabled
    }

    if (sdk >= SDK_S) {
        config[CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY] = nrAvailabilities(settings.nrSAEnabled)
    }

    if (sdk >= SDK_TIRAMISU) {
        config[CarrierConfigManager.KEY_CARRIER_CROSS_SIM_IMS_AVAILABLE_BOOL] = settings.crossSIMEnabled
        config[CarrierConfigManager.KEY_ENABLE_CROSS_SIM_CALLING_ON_OPPORTUNISTIC_DATA_BOOL] = settings.crossSIMEnabled
    }

    if (sdk >= SDK_R) {
        config[CarrierConfigManager.KEY_SHOW_IMS_REGISTRATION_STATUS_BOOL] = settings.showIMSinSIMInfo
        config[CarrierConfigManager.KEY_EDITABLE_WFC_MODE_BOOL] = settings.showVoWifiMode
        config[CarrierConfigManager.KEY_EDITABLE_WFC_ROAMING_MODE_BOOL] = settings.showVoWifiRoamingMode
        config[CarrierConfigManager.KEY_ALWAYS_SHOW_DATA_RAT_ICON_BOOL] = settings.alwaysDataRATIcon
        config[CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL] = settings.show4GForLteEnabled
        config[CarrierConfigManager.KEY_HIDE_LTE_PLUS_DATA_ICON_BOOL] = settings.hideEnhancedDataIconEnabled
    }

    if (sdk >= SDK_Q) {
        config[CarrierConfigManager.KEY_CARRIER_SUPPORTS_SS_OVER_UT_BOOL] = settings.ssOverUtEnabled
        config[CarrierConfigManager.KEY_EDITABLE_ENHANCED_4G_LTE_BOOL] = settings.is4GPlusEnabled
        config[CarrierConfigManager.KEY_ENHANCED_4G_LTE_ON_BY_DEFAULT_BOOL] = settings.is4GPlusEnabled
        config[CarrierConfigManager.KEY_HIDE_ENHANCED_4G_LTE_BOOL] = !settings.is4GPlusEnabled
    }

    return config
}

/** Values of KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY: SA off leaves NSA, as stock Pixel configs do. */
fun nrAvailabilities(saEnabled: Boolean): IntArray =
    if (saEnabled) {
        intArrayOf(CARRIER_NR_AVAILABILITY_NSA, CARRIER_NR_AVAILABILITY_SA)
    } else {
        intArrayOf(CARRIER_NR_AVAILABILITY_NSA)
    }

// Build.VERSION_CODES, spelled out so the pure code needs no Android class at runtime.
private const val SDK_Q = 29
private const val SDK_R = 30
private const val SDK_S = 31
private const val SDK_TIRAMISU = 33
private const val SDK_UPSIDE_DOWN_CAKE = 34
