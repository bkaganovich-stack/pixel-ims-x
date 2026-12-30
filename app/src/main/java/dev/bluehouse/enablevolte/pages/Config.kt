package dev.bluehouse.enablevolte.pages

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build.VERSION
import android.os.Build.VERSION_CODES
import android.telephony.CarrierConfigManager
import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import dev.bluehouse.enablevolte.AutoApplyNotifier
import dev.bluehouse.enablevolte.AutoApplyWorker
import dev.bluehouse.enablevolte.BindingDecision
import dev.bluehouse.enablevolte.CallStateReader
import dev.bluehouse.enablevolte.CarrierModer
import dev.bluehouse.enablevolte.ImsStack
import dev.bluehouse.enablevolte.ImsStackDetector
import dev.bluehouse.enablevolte.InCallDecision
import dev.bluehouse.enablevolte.PersistentVoLteControl
import dev.bluehouse.enablevolte.PersistentVoLteSupport
import dev.bluehouse.enablevolte.R
import dev.bluehouse.enablevolte.SettingsRepository
import dev.bluehouse.enablevolte.ShizukuStatus
import dev.bluehouse.enablevolte.SubscriptionModer
import dev.bluehouse.enablevolte.SubscriptionSettings
import dev.bluehouse.enablevolte.checkShizukuPermission
import dev.bluehouse.enablevolte.hasManagedAdvanced
import dev.bluehouse.enablevolte.components.BackupCallingNotice
import dev.bluehouse.enablevolte.components.BooleanPropertyView
import dev.bluehouse.enablevolte.components.ClickablePropertyView
import dev.bluehouse.enablevolte.components.HeaderText
import dev.bluehouse.enablevolte.components.InfiniteLoadingDialog
import dev.bluehouse.enablevolte.components.RadioSelectPropertyView
import dev.bluehouse.enablevolte.components.UserAgentPropertyView
import dev.bluehouse.enablevolte.configDiagnosticsRoute
import dev.bluehouse.enablevolte.configDumpRoute
import dev.bluehouse.enablevolte.configEditRoute
import dev.bluehouse.enablevolte.inCallDecision
import dev.bluehouse.enablevolte.persistentVoLteControl
import dev.bluehouse.enablevolte.persistentVoLteSupport
import dev.bluehouse.enablevolte.resolveSim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Suppress("ktlint:standard:function-naming")
@Composable
fun Config(
    navController: NavController,
    subId: Int,
) {
    val TAG = "HomeActivity:Config"

    val context = LocalContext.current
    // Wrap in remember so Shizuku IPC is not called on every recomposition
    // (e.g. when file picker opens/closes). Without remember, a momentary
    // Shizuku hiccup on the recomposition triggered by the picker returning
    // would throw and crash the entire Composable.
    val moder = remember { SubscriptionModer(context, subId) }
    val carrierModer = remember { CarrierModer(context) }
    val carrierName = remember { try { moder.carrierName } catch (e: Exception) { "" } }
    val scrollState = rememberScrollState()
    val repo = remember { SettingsRepository(context) }
    val cannotFindKeyText = stringResource(R.string.cannot_find_key)
    var configurable by rememberSaveable { mutableStateOf(false) }
    var voLTEEnabled by rememberSaveable { mutableStateOf(false) }
    var persistentVoLTE by rememberSaveable { mutableStateOf(false) }
    var voNREnabled by rememberSaveable { mutableStateOf(false) }
    var nrSAEnabled by rememberSaveable { mutableStateOf(false) }
    var crossSIMEnabled by rememberSaveable { mutableStateOf(false) }
    var voWiFiEnabled by rememberSaveable { mutableStateOf(false) }
    var voWiFiEnabledWhileRoaming by rememberSaveable { mutableStateOf(false) }
    var showIMSinSIMInfo by rememberSaveable { mutableStateOf(false) }
    var allowAddingAPNs by rememberSaveable { mutableStateOf(false) }
    var showVoWifiMode by rememberSaveable { mutableStateOf(false) }
    var showVoWifiRoamingMode by rememberSaveable { mutableStateOf(false) }
    var wfcSpnFormatIndex by rememberSaveable { mutableIntStateOf(0) }
    var showVoWifiIcon by rememberSaveable { mutableStateOf(false) }
    var alwaysDataRATIcon by rememberSaveable { mutableStateOf(false) }
    var supportWfcWifiOnly by rememberSaveable { mutableStateOf(false) }
    var vtEnabled by rememberSaveable { mutableStateOf(false) }
    var ssOverUtEnabled by rememberSaveable { mutableStateOf(false) }
    var ssOverCDMAEnabled by rememberSaveable { mutableStateOf(false) }
    var show4GForLteEnabled by rememberSaveable { mutableStateOf(false) }
    var hideEnhancedDataIconEnabled by rememberSaveable { mutableStateOf(false) }
    var is4GPlusEnabled by rememberSaveable { mutableStateOf(false) }
    var configuredUserAgent: String? by rememberSaveable { mutableStateOf("") }
    var preferWifiCallingByDefault by rememberSaveable { mutableStateOf(true) }

    // Null: not managed by us. The switch then shows what the live config says.
    var ussdOverIms by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var liveUssdOverIms by rememberSaveable { mutableStateOf(false) }
    var smsOverIms by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var liveSmsOverIms by rememberSaveable { mutableStateOf(false) }
    var voLteProvisioned by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var liveVoLteProvisioned by rememberSaveable { mutableStateOf(false) }
    var voLteProvisioningNotRequired by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var liveVoLteProvisioningNotRequired by rememberSaveable { mutableStateOf(false) }
    var voLteWhileRoaming by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var liveVoLteWhileRoaming by rememberSaveable { mutableStateOf(false) }
    var voWifiOnByDefault by rememberSaveable { mutableStateOf<Boolean?>(null) }
    // The advanced block is shown after 7 taps on the version (Home), or while any of its
    // settings is set: an applied setting must never be out of sight.
    var advancedShown by rememberSaveable { mutableStateOf(repo.advancedSettingsShown) }
    var liveVoWifiOnByDefault by rememberSaveable { mutableStateOf(false) }
    val isShannon = remember { ImsStackDetector.get(context) == ImsStack.SHANNON }
    val optInSupport = remember { ImsStackDetector.get(context).persistentVoLteSupport }
    var canRestoreOptIn by rememberSaveable { mutableStateOf(false) }
    var loading by rememberSaveable { mutableStateOf(true) }
    var simSlotIndex by rememberSaveable { mutableIntStateOf(-1) }

    // SIM binding: the bucket this card's settings live in (not always its slot), the card's
    // identity hash, and whether the bucket holds another card's settings awaiting a choice.
    var storageSlot by rememberSaveable { mutableIntStateOf(-1) }
    var simIdentity by rememberSaveable { mutableStateOf<String?>(null) }
    var awaitsChoice by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // ── Save current UI state to SharedPreferences ────────────────────────────
    // Must be declared before the launcher lambdas that reference it.
    fun currentSettings() =
        SubscriptionSettings(
                voLTEEnabled = voLTEEnabled,
                persistentVoLTE = persistentVoLTE,
                voNREnabled = voNREnabled,
                nrSAEnabled = nrSAEnabled,
                crossSIMEnabled = crossSIMEnabled,
                voWiFiEnabled = voWiFiEnabled,
                voWiFiEnabledWhileRoaming = voWiFiEnabledWhileRoaming,
                showIMSinSIMInfo = showIMSinSIMInfo,
                allowAddingAPNs = allowAddingAPNs,
                showVoWifiMode = showVoWifiMode,
                showVoWifiRoamingMode = showVoWifiRoamingMode,
                wfcSpnFormatIndex = wfcSpnFormatIndex,
                showVoWifiIcon = showVoWifiIcon,
                alwaysDataRATIcon = alwaysDataRATIcon,
                supportWfcWifiOnly = supportWfcWifiOnly,
                vtEnabled = vtEnabled,
                ssOverUtEnabled = ssOverUtEnabled,
                ssOverCDMAEnabled = ssOverCDMAEnabled,
                show4GForLteEnabled = show4GForLteEnabled,
                hideEnhancedDataIconEnabled = hideEnhancedDataIconEnabled,
                is4GPlusEnabled = is4GPlusEnabled,
                userAgent = configuredUserAgent ?: "",
                preferWifiCallingByDefault = preferWifiCallingByDefault,
                ussdOverIms = ussdOverIms,
                smsOverIms = smsOverIms,
                voLteProvisioned = voLteProvisioned,
                voLteProvisioningNotRequired = voLteProvisioningNotRequired,
                voLteWhileRoaming = voLteWhileRoaming,
                voWifiOnByDefault = voWifiOnByDefault,
            )

    fun saveCurrentSettings() {
        // Never overwrite another card's settings before the user has picked an option.
        if (storageSlot < 0 || awaitsChoice) return
        repo.saveSlotSettings(storageSlot, currentSettings(), simIdentity)
    }

    /** Works out which saved settings belong to this card; adopts unbound ones. Shizuku IPC. */
    fun resolveBinding() {
        simSlotIndex = try { moder.simSlotIndex } catch (e: Exception) { -1 }
        val sim = if (simSlotIndex >= 0) resolveSim(context, repo, subId) else null
        if (sim == null) {
            storageSlot = simSlotIndex
            simIdentity = null
            awaitsChoice = false
            return
        }
        storageSlot = sim.storageSlot
        simIdentity = sim.identity
        awaitsChoice = sim.awaitsChoice
        val decision = sim.decision
        if (decision is BindingDecision.Apply && decision.adopt && sim.identity != null) {
            repo.bindSlot(decision.fromSlot, sim.identity)
        }
    }

    // Must be declared before the launcher lambdas that reference it.
    fun loadFlags() {
        Log.d(TAG, "loadFlags")
        // One fetch of the carrier config for all the reads below, not one per key.
        moder.withConfigSnapshot {
            simSlotIndex = try { moder.simSlotIndex } catch (e: Exception) { -1 }
            // App-side choices with no single carrier config key behind them: keep what was saved.
            val saved = if (storageSlot >= 0 && !awaitsChoice) repo.loadSlotSettings(storageSlot) else null
            preferWifiCallingByDefault = saved?.preferWifiCallingByDefault ?: true
            ussdOverIms = saved?.ussdOverIms
            smsOverIms = saved?.smsOverIms
            voLteProvisioned = saved?.voLteProvisioned
            voLteProvisioningNotRequired = saved?.voLteProvisioningNotRequired
            voLteWhileRoaming = saved?.voLteWhileRoaming
            voWifiOnByDefault = saved?.voWifiOnByDefault
            // Re-read: the version taps on Home may have changed it since this screen was saved.
            advancedShown = repo.advancedSettingsShown
            liveVoLteProvisioned =
                try {
                    moder.isVoLteProvisionedConfig
                } catch (e: Exception) {
                    false
                }
            liveVoLteProvisioningNotRequired =
                try {
                    moder.isVoLteProvisioningNotRequiredConfig
                } catch (e: Exception) {
                    false
                }
            liveVoLteWhileRoaming =
                VERSION.SDK_INT >= VERSION_CODES.TIRAMISU &&
                try {
                    moder.isVoLteWhileRoamingConfig
                } catch (e: Exception) {
                    false
                }
            liveVoWifiOnByDefault =
                VERSION.SDK_INT >= VERSION_CODES.R &&
                try {
                    moder.isVoWifiOnByDefaultConfig
                } catch (e: Exception) {
                    false
                }
            liveSmsOverIms =
                VERSION.SDK_INT >= VERSION_CODES.S &&
                try {
                    moder.isSmsOverImsConfigured
                } catch (e: Exception) {
                    false
                }
            liveUssdOverIms =
                VERSION.SDK_INT >= VERSION_CODES.S &&
                try {
                    moder.isUssdOverImsConfigured
                } catch (e: Exception) {
                    false
                }
            voLTEEnabled = moder.isVoLteConfigEnabled
            persistentVoLTE =
                VERSION.SDK_INT >= VERSION_CODES.S &&
                try {
                    moder.isVoImsOptInEnabled
                } catch (e: Exception) {
                    Log.w(TAG, "Could not read VoIMS opt-in", e)
                    false
                }
            canRestoreOptIn = optInSupport == PersistentVoLteSupport.UNSUPPORTED && persistentVoLTE && moder.canRestoreOriginalOptIn(repo)
            voNREnabled = VERSION.SDK_INT >= VERSION_CODES.UPSIDE_DOWN_CAKE && moder.isVoNrConfigEnabled
            nrSAEnabled = VERSION.SDK_INT >= VERSION_CODES.S && moder.isNRConfigEnabled
            crossSIMEnabled = moder.isCrossSIMConfigEnabled
            voWiFiEnabled = moder.isVoWifiConfigEnabled
            voWiFiEnabledWhileRoaming = moder.isVoWifiWhileRoamingEnabled
            showIMSinSIMInfo = VERSION.SDK_INT >= VERSION_CODES.R && moder.showIMSinSIMInfo
            allowAddingAPNs = moder.allowAddingAPNs
            showVoWifiMode = VERSION.SDK_INT >= VERSION_CODES.R && moder.showVoWifiMode
            showVoWifiRoamingMode = VERSION.SDK_INT >= VERSION_CODES.R && moder.showVoWifiRoamingMode
            wfcSpnFormatIndex = moder.wfcSpnFormatIndex
            showVoWifiIcon = moder.showVoWifiIcon
            alwaysDataRATIcon = VERSION.SDK_INT >= VERSION_CODES.R && moder.alwaysDataRATIcon
            supportWfcWifiOnly = moder.supportWfcWifiOnly
            vtEnabled = moder.isVtConfigEnabled
            ssOverUtEnabled = moder.ssOverUtEnabled
            ssOverCDMAEnabled = moder.ssOverCDMAEnabled
            show4GForLteEnabled = VERSION.SDK_INT >= VERSION_CODES.R && moder.isShow4GForLteEnabled
            hideEnhancedDataIconEnabled = VERSION.SDK_INT >= VERSION_CODES.R && moder.isHideEnhancedDataIconEnabled
            is4GPlusEnabled = moder.is4GPlusEnabled
            configuredUserAgent =
                try {
                    moder.userAgentConfig
                } catch (e: java.lang.NullPointerException) {
                    null
                }
            // Persist whatever the system currently reports
            saveCurrentSettings()
        }
    }

    // After a reboot the saved settings may not be back yet: auto-apply waits for Shizuku
    // and backs off between retries. loadFlags() snapshots whatever the system reports into
    // the saved settings, so reading first would replace the user's settings with carrier
    // defaults — and auto-apply would then faithfully "restore" those. Put them back first.
    // In a call the IMS restart waits for its end, as in AutoApplyWorker: opening a screen must
    // not drop the call. The write itself cannot wait, for the reason above.
    suspend fun restorePendingSettings() {
        if (!repo.autoApplyEnabled || !repo.needsApply()) return
        if (storageSlot < 0 || awaitsChoice) return
        val saved = repo.loadSlotSettings(storageSlot) ?: return
        if (!moder.matchesSettings(saved)) {
            val mayReset = {
                val idle = inCallDecision(CallStateReader(context).read()) == InCallDecision.PROCEED
                if (!idle) repo.markPendingImsRestart(simSlotIndex)
                idle
            }
            val result = moder.applyAllSettings(saved, mayReset).get()
            if (result.resetDeferred) AutoApplyWorker.enqueueAfterCall(context)
            Log.i(TAG, "restored pending settings from slot $storageSlot before reading: ok=${result.ok} ${result.error ?: ""}")
            moder.reportApply(simSlotIndex, result)
        }
    }

    /** "Apply them to this SIM": the other card's settings become this card's. */
    fun takeOverSettings() {
        val slot = storageSlot
        val identity = simIdentity ?: return
        scope.launch {
            loading = true
            withContext(Dispatchers.IO) {
                val settings = repo.loadSlotSettings(slot)
                repo.bindSlot(slot, identity)
                awaitsChoice = false
                AutoApplyNotifier.cancelNewSim(context, simSlotIndex)
                if (settings != null) {
                    val result = moder.applyAllSettings(settings).get()
                    Log.i(TAG, "applied the other SIM's settings from slot $slot: ok=${result.ok} ${result.error ?: ""}")
                    moder.reportApply(simSlotIndex, result)
                    if (settings.persistentVoLTE && VERSION.SDK_INT >= VERSION_CODES.S) {
                        moder.setPersistentVoLTE(true, repo).get()
                    }
                }
                loadFlags()
            }
            loading = false
        }
    }

    /** "Start fresh": forget the other card's settings and start from this card's own config. */
    fun startFresh() {
        val slot = storageSlot
        scope.launch {
            loading = true
            withContext(Dispatchers.IO) {
                repo.clearSlot(slot)
                awaitsChoice = false
                AutoApplyNotifier.cancelNewSim(context, simSlotIndex)
                loadFlags()
            }
            loading = false
        }
    }

    LaunchedEffect(true) {
        if (checkShizukuPermission(0) == ShizukuStatus.GRANTED) {
            if (carrierModer.deviceSupportsIMS && subId >= 0) {
                configurable =
                    try {
                        withContext(Dispatchers.IO) {
                            resolveBinding()
                            restorePendingSettings()
                            loadFlags()
                            loading = false
                        }
                        true
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to load config flags", e)
                        loading = false
                        false
                    }
            } else {
                loading = false
                configurable = false
            }
        } else {
            loading = false
            configurable = false
        }
    }

    if (loading) {
        InfiniteLoadingDialog()
    } else if (awaitsChoice) {
        Column(modifier = Modifier.padding(Dp(16f))) {
            ForeignSettingsBanner(onTakeOver = { takeOverSettings() }, onStartFresh = { startFresh() })
        }
    } else {
        Column(modifier = Modifier.padding(Dp(16f)).verticalScroll(scrollState)) {
            ClickablePropertyView(
                label = stringResource(R.string.diag_screen_title),
                value = stringResource(R.string.diag_entry_description),
            ) {
                navController.navigate(configDiagnosticsRoute(subId))
            }
            HeaderText(text = stringResource(R.string.feature_toggles))
            BooleanPropertyView(label = stringResource(R.string.enable_volte), toggled = voLTEEnabled) {
                voLTEEnabled =
                    if (voLTEEnabled) {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL, false)
                        false
                    } else {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL, true)
                        moder.scheduleImsRestart()
                        true
                    }
                saveCurrentSettings()
            }

            // Runs an opt-in change, then shows what the system actually holds, whether or not it worked.
            fun changeOptIn(
                target: Boolean,
                change: () -> Unit,
            ) {
                persistentVoLTE = target
                scope.launch(Dispatchers.IO) {
                    change()
                    val actual =
                        try {
                            VERSION.SDK_INT >= VERSION_CODES.S && moder.isVoImsOptInEnabled
                        } catch (e: Exception) {
                            target
                        }
                    withContext(Dispatchers.Main) {
                        persistentVoLTE = actual
                        saveCurrentSettings()
                    }
                }
            }

            val optInControl = persistentVoLteControl(optInSupport, persistentVoLTE, canRestoreOptIn)
            when (optInControl) {
                PersistentVoLteControl.SWITCH, PersistentVoLteControl.TURN_OFF ->
                    BooleanPropertyView(
                        label = stringResource(R.string.persistent_volte),
                        toggled = persistentVoLTE,
                        minSdk = VERSION_CODES.S,
                    ) {
                        if (VERSION.SDK_INT >= VERSION_CODES.S) {
                            val target = !persistentVoLTE
                            changeOptIn(target) { moder.setPersistentVoLTE(target, repo).get() }
                        }
                    }
                PersistentVoLteControl.RESTORE_ORIGINAL ->
                    ClickablePropertyView(
                        label = stringResource(R.string.persistent_volte_restore),
                        value = stringResource(R.string.persistent_volte_restore_description),
                    ) {
                        if (VERSION.SDK_INT >= VERSION_CODES.S) changeOptIn(false) { moder.restoreOriginalOptIn(repo).get() }
                    }
                PersistentVoLteControl.NONE -> Unit
            }
            Text(
                text =
                    stringResource(
                        when (optInSupport) {
                            PersistentVoLteSupport.EXPECTED -> R.string.persistent_volte_hint
                            PersistentVoLteSupport.UNKNOWN -> R.string.persistent_volte_unknown
                            PersistentVoLteSupport.UNSUPPORTED ->
                                if (optInControl == PersistentVoLteControl.TURN_OFF) {
                                    R.string.persistent_volte_no_effect
                                } else {
                                    R.string.persistent_volte_unsupported
                                }
                        },
                    ),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.outline,
            )

            BooleanPropertyView(
                label = stringResource(R.string.enable_vonr),
                toggled = voNREnabled,
                minSdk = VERSION_CODES.UPSIDE_DOWN_CAKE,
            ) {
                if (VERSION.SDK_INT >= VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    voNREnabled =
                        if (voNREnabled) {
                            moder.updateCarrierConfig(CarrierConfigManager.KEY_VONR_ENABLED_BOOL, false)
                            moder.updateCarrierConfig(CarrierConfigManager.KEY_VONR_SETTING_VISIBILITY_BOOL, false)
                            false
                        } else {
                            moder.updateCarrierConfig(CarrierConfigManager.KEY_VONR_ENABLED_BOOL, true)
                            moder.updateCarrierConfig(CarrierConfigManager.KEY_VONR_SETTING_VISIBILITY_BOOL, true)
                            moder.scheduleImsRestart()
                            true
                        }
                    saveCurrentSettings()
                }
            }

            BooleanPropertyView(
                label = stringResource(R.string.enable_nr_sa),
                toggled = nrSAEnabled,
                minSdk = VERSION_CODES.S,
            ) {
                if (VERSION.SDK_INT >= VERSION_CODES.S) {
                    nrSAEnabled = !nrSAEnabled
                    moder.updateNRAvailabilities(nrSAEnabled)
                    saveCurrentSettings()
                }
            }

            BooleanPropertyView(
                label = stringResource(R.string.enable_crosssim),
                toggled = crossSIMEnabled,
                minSdk = VERSION_CODES.TIRAMISU,
            ) {
                if (VERSION.SDK_INT >= VERSION_CODES.TIRAMISU) {
                    crossSIMEnabled = !crossSIMEnabled
                    moder.setBackupCalling(crossSIMEnabled)
                    saveCurrentSettings()
                }
            }
            if (VERSION.SDK_INT >= VERSION_CODES.TIRAMISU) BackupCallingNotice(moder, enabled = crossSIMEnabled)
            BooleanPropertyView(label = stringResource(R.string.enable_vowifi), toggled = voWiFiEnabled) {
                voWiFiEnabled =
                    if (voWiFiEnabled) {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_WFC_IMS_AVAILABLE_BOOL, false)
                        false
                    } else {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_WFC_IMS_AVAILABLE_BOOL, true)
                        // Coalesced with the restart applyImsExtras asks for below.
                        moder.scheduleImsRestart()
                        true
                    }
                saveCurrentSettings()
                // Re-derive the keys that depend on VoWiFi (default Wi-Fi calling mode).
                moder.applyImsExtras(currentSettings())
            }
            BooleanPropertyView(label = stringResource(R.string.enable_vowifi_while_roamed), toggled = voWiFiEnabledWhileRoaming) {
                voWiFiEnabledWhileRoaming =
                    if (voWiFiEnabledWhileRoaming) {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_DEFAULT_WFC_IMS_ROAMING_ENABLED_BOOL, false)
                        false
                    } else {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_DEFAULT_WFC_IMS_ROAMING_ENABLED_BOOL, true)
                        moder.scheduleImsRestart()
                        true
                    }
                saveCurrentSettings()
                if (voWiFiEnabledWhileRoaming) moder.applyImsExtras(currentSettings())
            }
            BooleanPropertyView(label = stringResource(R.string.prefer_wifi_calling_by_default), toggled = preferWifiCallingByDefault) {
                preferWifiCallingByDefault = !preferWifiCallingByDefault
                saveCurrentSettings()
                moder.applyImsExtras(currentSettings())
            }
            Text(
                text = stringResource(R.string.prefer_wifi_calling_by_default_hint),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.outline,
            )
            if (VERSION.SDK_INT >= VERSION_CODES.Q) {
                BooleanPropertyView(
                    label = stringResource(R.string.enable_ss_over_ut),
                    toggled = ssOverUtEnabled,
                ) {
                    ssOverUtEnabled =
                        if (ssOverUtEnabled) {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_CARRIER_SUPPORTS_SS_OVER_UT_BOOL,
                                false,
                            )
                            false
                        } else {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_CARRIER_SUPPORTS_SS_OVER_UT_BOOL,
                                true,
                            )
                            moder.scheduleImsRestart()
                            true
                        }
                    saveCurrentSettings()
                }
            }
            BooleanPropertyView(label = stringResource(R.string.enable_ss_over_cdma), toggled = ssOverCDMAEnabled) {
                ssOverCDMAEnabled =
                    if (ssOverCDMAEnabled) {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_SUPPORT_SS_OVER_CDMA_BOOL, false)
                        false
                    } else {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_SUPPORT_SS_OVER_CDMA_BOOL, true)
                        moder.scheduleImsRestart()
                        true
                    }
                saveCurrentSettings()
            }
            BooleanPropertyView(label = stringResource(R.string.enable_video_calling_vt), toggled = vtEnabled) {
                vtEnabled =
                    if (vtEnabled) {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_VT_AVAILABLE_BOOL, false)
                        false
                    } else {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_VT_AVAILABLE_BOOL, true)
                        moder.scheduleImsRestart()
                        true
                    }
                saveCurrentSettings()
            }
            if (VERSION.SDK_INT >= VERSION_CODES.Q) {
                BooleanPropertyView(
                    label = stringResource(R.string.enable_enhanced_4g_lte_plus),
                    toggled = is4GPlusEnabled,
                ) {
                    is4GPlusEnabled =
                        if (is4GPlusEnabled) {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_EDITABLE_ENHANCED_4G_LTE_BOOL,
                                false,
                            )
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_ENHANCED_4G_LTE_ON_BY_DEFAULT_BOOL,
                                false,
                            )
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_HIDE_ENHANCED_4G_LTE_BOOL,
                                true,
                            )
                            false
                        } else {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_EDITABLE_ENHANCED_4G_LTE_BOOL,
                                true,
                            )
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_ENHANCED_4G_LTE_ON_BY_DEFAULT_BOOL,
                                true,
                            )
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_HIDE_ENHANCED_4G_LTE_BOOL,
                                false,
                            )
                            true
                        }
                    saveCurrentSettings()
                }
            }
            BooleanPropertyView(
                label = stringResource(R.string.ussd_over_ims),
                toggled = ussdOverIms ?: liveUssdOverIms,
                minSdk = VERSION_CODES.S,
            ) {
                if (VERSION.SDK_INT >= VERSION_CODES.S) {
                    ussdOverIms = !(ussdOverIms ?: liveUssdOverIms)
                    saveCurrentSettings()
                    moder.applyImsExtras(currentSettings())
                }
            }
            BooleanPropertyView(
                label = stringResource(R.string.sms_over_ims),
                toggled = smsOverIms ?: liveSmsOverIms,
                minSdk = VERSION_CODES.S,
            ) {
                if (VERSION.SDK_INT >= VERSION_CODES.S) {
                    smsOverIms = !(smsOverIms ?: liveSmsOverIms)
                    saveCurrentSettings()
                    moder.applyImsExtras(currentSettings())
                }
            }
            if (isShannon && VERSION.SDK_INT >= VERSION_CODES.S) {
                // Shannon IMS reads the AOSP imssms.* keys only in a separate mode; not
                // confirmed on a device yet.
                Text(
                    text = stringResource(R.string.may_have_no_effect_on_device),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            BooleanPropertyView(label = stringResource(R.string.allow_adding_apns), toggled = allowAddingAPNs) {
                allowAddingAPNs =
                    if (allowAddingAPNs) {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_ALLOW_ADDING_APNS_BOOL, false)
                        false
                    } else {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_ALLOW_ADDING_APNS_BOOL, true)
                        true
                    }
                saveCurrentSettings()
            }

            HeaderText(text = stringResource(R.string.string_values))
            UserAgentPropertyView(label = stringResource(R.string.user_agent), value = configuredUserAgent) {
                moder.updateCarrierConfig(moder.KEY_IMS_USER_AGENT, it)
                configuredUserAgent = it
                saveCurrentSettings()
            }

            HeaderText(text = stringResource(R.string.cosmetic_toggles))
            if (VERSION.SDK_INT >= VERSION_CODES.R) {
                BooleanPropertyView(
                    label = stringResource(R.string.show_vowifi_preference_in_settings),
                    toggled = showVoWifiMode,
                    minSdk = VERSION_CODES.R,
                ) {
                    showVoWifiMode =
                        if (showVoWifiMode) {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_EDITABLE_WFC_MODE_BOOL,
                                false,
                            )
                            false
                        } else {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_EDITABLE_WFC_MODE_BOOL,
                                true,
                            )
                            moder.scheduleImsRestart()
                            true
                        }
                    saveCurrentSettings()
                }
            }
            if (VERSION.SDK_INT >= VERSION_CODES.R) {
                BooleanPropertyView(
                    label = stringResource(R.string.show_vowifi_roaming_preference_in_settings),
                    toggled = showVoWifiRoamingMode,
                    minSdk = VERSION_CODES.R,
                ) {
                    showVoWifiRoamingMode =
                        if (showVoWifiRoamingMode) {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_EDITABLE_WFC_ROAMING_MODE_BOOL,
                                false,
                            )
                            false
                        } else {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_EDITABLE_WFC_ROAMING_MODE_BOOL,
                                true,
                            )
                            moder.scheduleImsRestart()
                            true
                        }
                    saveCurrentSettings()
                }
            }
            RadioSelectPropertyView(
                label = stringResource(R.string.wi_fi_calling_carrier_name_format),
                values =
                    arrayOf(
                        "%s".format(carrierName),
                        "%s Wi-Fi Calling".format(carrierName),
                        "WLAN Call",
                        "%s WLAN Call".format(carrierName),
                        "%s Wi-Fi".format(carrierName),
                        "WiFi Calling | %s".format(carrierName),
                        "%s VoWifi".format(carrierName),
                        "Wi-Fi Calling",
                        "Wi-Fi",
                        "WiFi Calling",
                        "VoWifi",
                        "%s WiFi Calling".format(carrierName),
                        "WiFi Call",
                    ),
                selectedIndex = wfcSpnFormatIndex,
            ) {
                moder.updateCarrierConfig(CarrierConfigManager.KEY_WFC_SPN_FORMAT_IDX_INT, it)
                wfcSpnFormatIndex = it
                saveCurrentSettings()
            }
            BooleanPropertyView(label = stringResource(R.string.show_wifi_only_for_vowifi), toggled = supportWfcWifiOnly) {
                supportWfcWifiOnly =
                    if (supportWfcWifiOnly) {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_WFC_SUPPORTS_WIFI_ONLY_BOOL, false)
                        false
                    } else {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_WFC_SUPPORTS_WIFI_ONLY_BOOL, true)
                        moder.scheduleImsRestart()
                        true
                    }
                saveCurrentSettings()
            }
            BooleanPropertyView(label = stringResource(R.string.show_vowifi_icon), toggled = showVoWifiIcon) {
                showVoWifiIcon =
                    if (showVoWifiIcon) {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_SHOW_WIFI_CALLING_ICON_IN_STATUS_BAR_BOOL, false)
                        false
                    } else {
                        moder.updateCarrierConfig(CarrierConfigManager.KEY_SHOW_WIFI_CALLING_ICON_IN_STATUS_BAR_BOOL, true)
                        true
                    }
                saveCurrentSettings()
            }
            if (VERSION.SDK_INT >= VERSION_CODES.R) {
                BooleanPropertyView(
                    label = stringResource(R.string.always_show_data_icon),
                    toggled = alwaysDataRATIcon,
                    minSdk = VERSION_CODES.R,
                ) {
                    alwaysDataRATIcon =
                        if (alwaysDataRATIcon) {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_ALWAYS_SHOW_DATA_RAT_ICON_BOOL,
                                false,
                            )
                            false
                        } else {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_ALWAYS_SHOW_DATA_RAT_ICON_BOOL,
                                true,
                            )
                            true
                        }
                    saveCurrentSettings()
                }
                BooleanPropertyView(
                    label = stringResource(R.string.show_4g_for_lte_data_icon),
                    toggled = show4GForLteEnabled,
                    minSdk = VERSION_CODES.R,
                ) {
                    show4GForLteEnabled =
                        if (show4GForLteEnabled) {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL,
                                false,
                            )
                            false
                        } else {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL,
                                true,
                            )
                            true
                        }
                    saveCurrentSettings()
                }
                BooleanPropertyView(
                    label = stringResource(R.string.hide_enhanced_data_icon),
                    toggled = hideEnhancedDataIconEnabled,
                    minSdk = VERSION_CODES.R,
                ) {
                    hideEnhancedDataIconEnabled =
                        if (hideEnhancedDataIconEnabled) {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_HIDE_LTE_PLUS_DATA_ICON_BOOL,
                                false,
                            )
                            false
                        } else {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_HIDE_LTE_PLUS_DATA_ICON_BOOL,
                                true,
                            )
                            true
                        }
                    saveCurrentSettings()
                }
                BooleanPropertyView(
                    label = stringResource(R.string.show_ims_status_in_sim_status),
                    toggled = showIMSinSIMInfo,
                    minSdk = VERSION_CODES.R,
                ) {
                    showIMSinSIMInfo =
                        if (showIMSinSIMInfo) {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_SHOW_IMS_REGISTRATION_STATUS_BOOL,
                                false,
                            )
                            false
                        } else {
                            moder.updateCarrierConfig(
                                CarrierConfigManager.KEY_SHOW_IMS_REGISTRATION_STATUS_BOOL,
                                true,
                            )
                            true
                        }
                    saveCurrentSettings()
                }
            }

            if (VERSION.SDK_INT >= VERSION_CODES.TIRAMISU) {
                val statusBarManager: StatusBarManager = context.getSystemService(StatusBarManager::class.java)

                HeaderText(text = stringResource(R.string.qstile))
                ClickablePropertyView(
                    label = stringResource(R.string.add_status_tile),
                    value = "",
                ) {
                    statusBarManager.requestAddTileService(
                        ComponentName(
                            context,
                            // TODO: what happens if someone tries to use this feature from a triple(or even dual)-SIM phone?
                            Class.forName("dev.bluehouse.enablevolte.SIM${simSlotIndex + 1}IMSStatusQSTileService"),
                        ),
                        context.getString(R.string.qs_status_tile_title, (simSlotIndex + 1).toString()),
                        Icon.createWithResource(context, R.drawable.ic_launcher_foreground),
                        {},
                        {},
                    )
                }
                ClickablePropertyView(
                    label = stringResource(R.string.add_toggle_tile),
                    value = "",
                ) {
                    statusBarManager.requestAddTileService(
                        ComponentName(
                            context,
                            Class.forName("dev.bluehouse.enablevolte.SIM${simSlotIndex + 1}VoLTEConfigToggleQSTileService"),
                        ),
                        context.getString(R.string.qs_toggle_tile_title, (simSlotIndex + 1).toString()),
                        Icon.createWithResource(context, R.drawable.ic_launcher_foreground),
                        {},
                        {},
                    )
                }
            }
            HeaderText(text = stringResource(R.string.miscellaneous))
            ClickablePropertyView(
                label = stringResource(R.string.reset_all_settings),
                value = stringResource(R.string.reverts_to_carrier_default),
            ) {
                val cleared = moder.clearCarrierConfig()
                val restored = moder.restorePersistentVoLTE(repo)
                val crossSimRestored = moder.restoreBackupCallingFlag(repo)
                scope.launch {
                    withContext(Dispatchers.IO) {
                        // Back to "not managed", or auto-apply would write these keys again.
                        if (storageSlot >= 0) {
                            repo.loadSlotSettings(storageSlot)?.let {
                                repo.saveSlotSettings(
                                    storageSlot,
                                    it.copy(
                                        ussdOverIms = null,
                                        smsOverIms = null,
                                        voLteProvisioned = null,
                                        voLteProvisioningNotRequired = null,
                                        voLteWhileRoaming = null,
                                        voWifiOnByDefault = null,
                                    ),
                                )
                            }
                        }
                        // Wait for all three: re-reading earlier would show the old values.
                        cleared.get()
                        restored.get()
                        crossSimRestored.get()
                        loadFlags()
                    }
                }
            }
            ClickablePropertyView(
                label = stringResource(R.string.expert_mode),
                value = "",
            ) {
                navController.navigate(configEditRoute(subId))
            }
            ClickablePropertyView(
                label = stringResource(R.string.dump_config),
                value = "",
            ) {
                navController.navigate(configDumpRoute(subId))
            }
            ClickablePropertyView(
                label = stringResource(R.string.restart_ims_registration),
                value = "",
            ) {
                moder.restartIMSRegistration()
            }

            val advancedManaged = hasManagedAdvanced(currentSettings())
            if (advancedShown || advancedManaged) {
                // Advanced VoLTE (item 2). Each switch shows the carrier's value until tapped;
                // the first tap makes the key managed, written now and by auto-apply.
                HeaderText(text = stringResource(R.string.advanced_volte))
                Text(
                    text = stringResource(R.string.advanced_volte_intro),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
                AdvancedSwitch(
                    label = stringResource(R.string.volte_provisioned),
                    managed = voLteProvisioned != null,
                    toggled = voLteProvisioned ?: liveVoLteProvisioned,
                ) {
                    voLteProvisioned = !(voLteProvisioned ?: liveVoLteProvisioned)
                    saveCurrentSettings()
                    moder.applyImsExtras(currentSettings())
                }
                AdvancedSwitch(
                    label = stringResource(R.string.volte_provisioning_not_required),
                    managed = voLteProvisioningNotRequired != null,
                    toggled = voLteProvisioningNotRequired ?: liveVoLteProvisioningNotRequired,
                ) {
                    voLteProvisioningNotRequired = !(voLteProvisioningNotRequired ?: liveVoLteProvisioningNotRequired)
                    saveCurrentSettings()
                    moder.applyImsExtras(currentSettings())
                }
                Text(
                    text = stringResource(R.string.volte_provisioning_hint),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
                AdvancedSwitch(
                    label = stringResource(R.string.volte_while_roaming),
                    managed = voLteWhileRoaming != null,
                    toggled = voLteWhileRoaming ?: liveVoLteWhileRoaming,
                    minSdk = VERSION_CODES.TIRAMISU,
                ) {
                    if (VERSION.SDK_INT >= VERSION_CODES.TIRAMISU) {
                        voLteWhileRoaming = !(voLteWhileRoaming ?: liveVoLteWhileRoaming)
                        saveCurrentSettings()
                        moder.applyImsExtras(currentSettings())
                    }
                }
                AdvancedSwitch(
                    label = stringResource(R.string.vowifi_on_by_default),
                    managed = voWifiOnByDefault != null,
                    toggled = voWifiOnByDefault ?: liveVoWifiOnByDefault,
                    minSdk = VERSION_CODES.R,
                    enabled = voWiFiEnabled,
                ) {
                    if (VERSION.SDK_INT >= VERSION_CODES.R && voWiFiEnabled) {
                        voWifiOnByDefault = !(voWifiOnByDefault ?: liveVoWifiOnByDefault)
                        saveCurrentSettings()
                        moder.applyImsExtras(currentSettings())
                    }
                }
                Text(
                    text =
                        stringResource(
                            if (voWiFiEnabled) R.string.vowifi_on_by_default_hint else R.string.needs_vowifi_on,
                        ),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
                if (advancedManaged) {
                    Text(
                        text = stringResource(R.string.advanced_shown_while_set),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                    )
                } else {
                    ClickablePropertyView(
                        label = stringResource(R.string.hide_advanced_settings),
                        value = stringResource(R.string.hide_advanced_settings_hint),
                    ) {
                        repo.advancedSettingsShown = false
                        advancedShown = false
                    }
                }
            }
        }
    }
}

/** Shown instead of the switches while this card's slot holds another card's settings. */
@Suppress("ktlint:standard:function-naming")
@Composable
private fun ForeignSettingsBanner(
    onTakeOver: () -> Unit,
    onStartFresh: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth().padding(top = Dp(12f)),
    ) {
        Column(modifier = Modifier.padding(Dp(16f))) {
            Text(text = stringResource(R.string.foreign_settings_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.foreign_settings_body),
                fontSize = 14.sp,
                modifier = Modifier.padding(top = Dp(8f)),
            )
            Row(modifier = Modifier.padding(top = Dp(12f))) {
                Button(onClick = onTakeOver) { Text(stringResource(R.string.foreign_settings_apply)) }
                TextButton(onClick = onStartFresh, modifier = Modifier.padding(start = Dp(8f))) {
                    Text(stringResource(R.string.foreign_settings_start_fresh))
                }
            }
        }
    }
}

/** A switch of the advanced block, with whose value it shows: the carrier's or the user's. */
@Composable
private fun AdvancedSwitch(
    label: String,
    managed: Boolean,
    toggled: Boolean,
    minSdk: Int = VERSION.SDK_INT,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    BooleanPropertyView(label = label, toggled = toggled, enabled = enabled, minSdk = minSdk) { onClick() }
    Text(
        text = stringResource(if (managed) R.string.value_set_by_you else R.string.value_from_carrier),
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.outline,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}
