package dev.bluehouse.enablevolte.pages

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Build.VERSION
import android.os.Build.VERSION_CODES
import android.provider.Settings
import android.telephony.SubscriptionInfo
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import dev.bluehouse.enablevolte.AdvancedTap
import dev.bluehouse.enablevolte.AdvancedTapCounter
import dev.bluehouse.enablevolte.AppExit
import dev.bluehouse.enablevolte.QsTiles
import dev.bluehouse.enablevolte.AutoApplyNotifier
import dev.bluehouse.enablevolte.BindingDecision
import dev.bluehouse.enablevolte.BootLog
import dev.bluehouse.enablevolte.BuildConfig
import dev.bluehouse.enablevolte.CarrierModer
import dev.bluehouse.enablevolte.ConflictDetector
import dev.bluehouse.enablevolte.CrashReports
import dev.bluehouse.enablevolte.R
import dev.bluehouse.enablevolte.SettingsRepository
import dev.bluehouse.enablevolte.ShizukuStatus
import dev.bluehouse.enablevolte.SubscriptionModer
import dev.bluehouse.enablevolte.SubscriptionSettings
import dev.bluehouse.enablevolte.VoLteCalls
import dev.bluehouse.enablevolte.VoLteStatus
import dev.bluehouse.enablevolte.checkShizukuPermission
import dev.bluehouse.enablevolte.components.BooleanPropertyView
import dev.bluehouse.enablevolte.components.ClickablePropertyView
import dev.bluehouse.enablevolte.components.HeaderText
import dev.bluehouse.enablevolte.components.OnLifecycleEvent
import dev.bluehouse.enablevolte.components.StringPropertyView
import dev.bluehouse.enablevolte.exitReasonName
import dev.bluehouse.enablevolte.getLatestAppVersion
import dev.bluehouse.enablevolte.migration.LegacyMigration
import dev.bluehouse.enablevolte.parseReleaseTag
import dev.bluehouse.enablevolte.releaseUrl
import dev.bluehouse.enablevolte.imsTechName
import dev.bluehouse.enablevolte.resolveSims
import dev.bluehouse.enablevolte.ui.theme.supportsDynamicColor
import dev.bluehouse.enablevolte.uniqueName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import rikka.shizuku.Shizuku

const val TAG = "HomeActivity:Home"

@Suppress("ktlint:standard:function-naming")
@Composable
fun Home(
    navController: NavController,
    subscriptions: List<SubscriptionInfo>,
    useSystemColors: Boolean,
    onUseSystemColorsChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val carrierModer = remember { CarrierModer(context) }
    val scrollState = rememberScrollState()
    val repo = remember { SettingsRepository(context) }
    val advancedTaps = remember { AdvancedTapCounter() }
    var advancedToast by remember { mutableStateOf<Toast?>(null) }
    val scope = rememberCoroutineScope()

    var shizukuEnabled by rememberSaveable { mutableStateOf(false) }
    var shizukuGranted by rememberSaveable { mutableStateOf(false) }
    var deviceIMSEnabled by rememberSaveable { mutableStateOf(false) }
    var autoApplyEnabled by rememberSaveable { mutableStateOf(repo.autoApplyEnabled) }
    var notificationsAllowed by remember { mutableStateOf(AutoApplyNotifier.hasPermission(context)) }
    // Not saveable: the boot log can be large and is cheap to re-read (upstream #489).
    // Read on the IO dispatcher; the first ON_RESUME fills it in.
    var bootLogText by remember { mutableStateOf("") }

    // Crashes and ANRs since the card was last dismissed (Android 11+; item 4).
    var crashExits by remember { mutableStateOf(listOf<AppExit>()) }
    LaunchedEffect(Unit) {
        crashExits = withContext(Dispatchers.IO) { CrashReports.pending(context) }
    }

    fun reloadBootLog() {
        scope.launch { bootLogText = withContext(Dispatchers.IO) { BootLog.readNewestFirst(context) } }
    }

    // By subId; a SIM missing from the map (not checked yet, or the check failed) shows "Unknown".
    var voLteStatus by remember { mutableStateOf(mapOf<Int, VoLteStatus>()) }
    var conflicts by remember { mutableStateOf(listOf<ConflictDetector.Conflict>()) }
    var newerVersion by rememberSaveable { mutableStateOf("") }

    // The old Pixel IMS app, if it is still installed (see LegacyMigration).
    var legacy by remember { mutableStateOf(LegacyMigration.detect(context)) }
    var legacyVersion by remember { mutableStateOf(LegacyMigration.legacyVersion(context)) }
    var migrating by remember { mutableStateOf(false) }
    var migrationMessage by remember { mutableStateOf<String?>(null) }

    OnLifecycleEvent { _, event ->
        // Back from the system uninstall dialog, or the old app was removed another way.
        if (event == Lifecycle.Event.ON_RESUME) {
            legacy = LegacyMigration.detect(context)
            legacyVersion = LegacyMigration.legacyVersion(context)
            // Auto-apply runs in the background while this screen stays alive; show what it wrote.
            reloadBootLog()
        }
    }

    fun moveFromLegacy() {
        migrating = true
        migrationMessage = null
        scope.launch {
            val outcome =
                withContext(Dispatchers.IO) {
                    LegacyMigration.exportFromLegacy(context).map { export ->
                        val copied = LegacyMigration.importExport(context, export)
                        copied to LegacyMigration.uninstallLegacy(context)
                    }
                }
            outcome
                .onSuccess { (copied, removed) ->
                    migrationMessage =
                        if (removed) {
                            context.getString(R.string.legacy_done, copied)
                        } else {
                            context.getString(R.string.legacy_copied_not_removed, copied)
                        }
                    if (!removed) context.startActivity(LegacyMigration.uninstallIntent())
                }.onFailure { e ->
                    Log.e(TAG, "Moving from the old app failed", e)
                    migrationMessage = context.getString(R.string.legacy_failed, e.message ?: e.javaClass.simpleName)
                }
            autoApplyEnabled = repo.autoApplyEnabled
            reloadBootLog()
            legacy = LegacyMigration.detect(context)
            legacyVersion = LegacyMigration.legacyVersion(context)
            migrating = false
        }
    }

    // The SIM list itself is loaded by PixelIMSApp and passed in. Each IMS check is a Binder
    // call through Shizuku, so they run on the IO dispatcher.
    suspend fun refreshImsStatus(sims: List<SubscriptionInfo>) {
        deviceIMSEnabled = carrierModer.deviceSupportsIMS
        if (sims.isEmpty() || !deviceIMSEnabled) {
            voLteStatus = mapOf()
            return
        }
        voLteStatus =
            withContext(Dispatchers.IO) {
                sims.associate { sim ->
                    sim.subscriptionId to SubscriptionModer(context, sim.subscriptionId).readVoLteStatus()
                }
            }
        // The IMS tiles show the same thing; let them read it too.
        QsTiles.requestRefresh(context)
    }

    // A new SIM list (PixelIMSApp reloads it on every ON_RESUME) or a fresh grant.
    LaunchedEffect(shizukuGranted, subscriptions) {
        if (!shizukuGranted) return@LaunchedEffect
        refreshImsStatus(subscriptions)
        val subIds = subscriptions.map { it.subscriptionId }
        conflicts = withContext(Dispatchers.IO) { ConflictDetector.detect(context, subIds) }
    }

    // Registration changes without the SIM list changing; check again on the way back.
    OnLifecycleEvent { _, event ->
        if (event == Lifecycle.Event.ON_RESUME && shizukuGranted) {
            scope.launch { refreshImsStatus(subscriptions) }
        }
    }

    // ── Reads current carrier config for every subscription via Shizuku
    //    and persists it to SharedPreferences so exportToJson() is always up-to-date.
    //    Must be called on a background thread (Shizuku IPC).
    fun saveAllSubscriptionSettings() {
        for (sim in resolveSims(context, repo, subscriptions)) {
            try {
                // Its slot still holds another card's settings, which the snapshot would overwrite.
                if (sim.awaitsChoice) continue
                val moder = SubscriptionModer(context, sim.subscriptionId)
                if (sim.slot < 0) continue
                val slot = sim.storageSlot
                // App-side choices with no single carrier config key behind them: keep what was saved.
                val saved = repo.loadSlotSettings(slot)
                // One fetch of the carrier config for all the reads below, not one per key.
                val current =
                    moder.withConfigSnapshot {
                        SubscriptionSettings(
                            voLTEEnabled = moder.isVoLteConfigEnabled,
                            persistentVoLTE =
                                VERSION.SDK_INT >= VERSION_CODES.S &&
                                    try {
                                        moder.isVoImsOptInEnabled
                                    } catch (e: Exception) {
                                        false
                                    },
                            voNREnabled = VERSION.SDK_INT >= VERSION_CODES.UPSIDE_DOWN_CAKE && moder.isVoNrConfigEnabled,
                            nrSAEnabled = VERSION.SDK_INT >= VERSION_CODES.S && moder.isNRConfigEnabled,
                            crossSIMEnabled = moder.isCrossSIMConfigEnabled,
                            voWiFiEnabled = moder.isVoWifiConfigEnabled,
                            voWiFiEnabledWhileRoaming = moder.isVoWifiWhileRoamingEnabled,
                            showIMSinSIMInfo = VERSION.SDK_INT >= VERSION_CODES.R && moder.showIMSinSIMInfo,
                            allowAddingAPNs = moder.allowAddingAPNs,
                            showVoWifiMode = VERSION.SDK_INT >= VERSION_CODES.R && moder.showVoWifiMode,
                            showVoWifiRoamingMode = VERSION.SDK_INT >= VERSION_CODES.R && moder.showVoWifiRoamingMode,
                            wfcSpnFormatIndex = moder.wfcSpnFormatIndex,
                            showVoWifiIcon = moder.showVoWifiIcon,
                            alwaysDataRATIcon = VERSION.SDK_INT >= VERSION_CODES.R && moder.alwaysDataRATIcon,
                            supportWfcWifiOnly = moder.supportWfcWifiOnly,
                            vtEnabled = moder.isVtConfigEnabled,
                            ssOverUtEnabled = moder.ssOverUtEnabled,
                            ssOverCDMAEnabled = moder.ssOverCDMAEnabled,
                            show4GForLteEnabled = VERSION.SDK_INT >= VERSION_CODES.R && moder.isShow4GForLteEnabled,
                            hideEnhancedDataIconEnabled = VERSION.SDK_INT >= VERSION_CODES.R && moder.isHideEnhancedDataIconEnabled,
                            is4GPlusEnabled = moder.is4GPlusEnabled,
                            userAgent = try { moder.userAgentConfig } catch (e: Exception) { "" } ?: "",
                            preferWifiCallingByDefault = saved?.preferWifiCallingByDefault ?: true,
                            ussdOverIms = saved?.ussdOverIms,
                            smsOverIms = saved?.smsOverIms,
                            voLteProvisioned = saved?.voLteProvisioned,
                            voLteProvisioningNotRequired = saved?.voLteProvisioningNotRequired,
                            voLteWhileRoaming = saved?.voLteWhileRoaming,
                            voWifiOnByDefault = saved?.voWifiOnByDefault,
                        )
                    }
                repo.saveSlotSettings(slot, current, sim.identity)
                Log.d(TAG, "Saved settings for slot $slot (subId=${sim.subscriptionId})")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to save settings for sub ${sim.subscriptionId}", e)
            }
        }
    }

    // Notifications only report auto-apply problems; refusing them changes nothing else.
    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationsAllowed = granted
        }

    fun requestNotifications() {
        if (VERSION.SDK_INT >= VERSION_CODES.TIRAMISU && !AutoApplyNotifier.hasPermission(context)) {
            repo.notificationPermissionAsked = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    OnLifecycleEvent { _, event ->
        // Back from the system notification settings.
        if (event == Lifecycle.Event.ON_RESUME) notificationsAllowed = AutoApplyNotifier.hasPermission(context)
    }

    // ── Export: snapshot ALL SIM settings via Shizuku, then write JSON ────────
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            try {
                // Read current settings from device for all SIMs and save to prefs.
                // Done on Default dispatcher (Shizuku IPC calls).
                if (subscriptions.isNotEmpty()) {
                    withContext(Dispatchers.Default) {
                        saveAllSubscriptionSettings()
                    }
                }
                val stream = context.contentResolver.openOutputStream(uri)
                if (stream == null) {
                    Log.e(TAG, "openOutputStream returned null for $uri")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, context.getString(R.string.settings_export_failed), Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }
                stream.use { it.write(repo.exportToJson().toByteArray(Charsets.UTF_8)) }
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, context.getString(R.string.settings_exported), Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, context.getString(R.string.settings_export_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // ── Import: parse JSON, apply settings to ALL matching SIMs ──────────────
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            try {
                val json = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.readBytes().toString(Charsets.UTF_8)
                } ?: return@launch
                repo.importFromJson(json)
                // Apply imported settings to every matching subscription, waiting for each
                // write so the toast reports what actually happened.
                var failed = 0
                withContext(Dispatchers.IO) {
                    // The import left every slot unbound, so each card adopts its slot's settings.
                    for (sim in resolveSims(context, repo, subscriptions)) {
                        try {
                            val moder = SubscriptionModer(context, sim.subscriptionId)
                            val slot = sim.storageSlot
                            val imported = if (sim.slot >= 0 && !sim.awaitsChoice) repo.loadSlotSettings(slot) else null
                            val decision = sim.decision
                            if (imported != null && decision is BindingDecision.Apply && decision.adopt && sim.identity != null) {
                                repo.bindSlot(slot, sim.identity)
                            }
                            if (imported != null) {
                                val result = moder.applyAllSettings(imported).get()
                                if (!result.ok) failed++
                                moder.reportApply(sim.slot, result)
                                if (imported.persistentVoLTE && VERSION.SDK_INT >= VERSION_CODES.S) {
                                    val optIn = moder.setPersistentVoLTE(true, repo).get()
                                    // A file from another phone may ask for what this one cannot do.
                                    if (!optIn.ok && !optIn.unsupported) failed++
                                    Log.i(TAG, "persistent VoLTE from the file: ok=${optIn.ok} unsupported=${optIn.unsupported}")
                                }
                                Log.d(TAG, "Applied imported settings for slot $slot: ok=${result.ok} ${result.error ?: ""}")
                            }
                        } catch (e: Exception) {
                            failed++
                            Log.w(TAG, "Failed to apply settings for sub ${sim.subscriptionId}", e)
                        }
                    }
                }
                withContext(Dispatchers.Main) {
                    val message = if (failed == 0) R.string.settings_imported else R.string.settings_import_partially_failed
                    Toast.makeText(context, context.getString(message), Toast.LENGTH_SHORT).show()
                }
            } catch (e: JSONException) {
                Log.e(TAG, "Import JSON parse error", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, context.getString(R.string.settings_import_invalid), Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, context.getString(R.string.settings_import_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        try {
            when (checkShizukuPermission(0)) {
                ShizukuStatus.GRANTED -> {
                    shizukuEnabled = true
                    // IMS status and conflicts follow in the LaunchedEffect keyed on this.
                    shizukuGranted = true
                }
                ShizukuStatus.NOT_GRANTED -> {
                    shizukuEnabled = true
                    Shizuku.addRequestPermissionResultListener { _, grantResult ->
                        if (grantResult == PackageManager.PERMISSION_GRANTED) {
                            shizukuGranted = true
                        }
                    }
                }
                else -> {
                    shizukuEnabled = false
                }
            }
        } catch (e: IllegalStateException) {
            shizukuEnabled = false
        }
        getLatestAppVersion {
            Log.d(TAG, "Fetched version $it")
            val latest = parseReleaseTag(it)
            val current = parseReleaseTag(BuildConfig.VERSION_NAME)
            if (latest != null && current != null && latest > current) {
                newerVersion = it
            }
        }
    }

    Column(modifier = Modifier.padding(Dp(16f)).verticalScroll(scrollState)) {
        if (crashExits.isNotEmpty()) {
            HeaderText(text = stringResource(R.string.crash_report_header))
            Text(
                text = stringResource(R.string.crash_report_text),
                fontSize = 14.sp,
            )
            for (exit in crashExits) {
                Text(
                    text = "${CrashReports.formatTime(exit.timestamp)}  ${exitReasonName(exit.reason)}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Text(
                text = stringResource(R.string.crash_report_privacy),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = {
                    val exits = crashExits
                    scope.launch {
                        val intent = withContext(Dispatchers.IO) { CrashReports.shareIntent(context, exits) }
                        context.startActivity(intent)
                    }
                }) {
                    Text(stringResource(R.string.crash_report_share))
                }
                TextButton(onClick = {
                    val exits = crashExits
                    crashExits = emptyList()
                    scope.launch(Dispatchers.IO) { CrashReports.dismiss(context, exits) }
                }) {
                    Text(stringResource(R.string.crash_report_dismiss))
                }
            }
        }
        if (legacy != LegacyMigration.Legacy.NONE || migrationMessage != null) {
            HeaderText(text = stringResource(R.string.legacy_header))
            if (legacy != LegacyMigration.Legacy.NONE) {
                val version = legacyVersion ?: ""
                Text(
                    text =
                        if (legacy == LegacyMigration.Legacy.SAME_KEY) {
                            stringResource(R.string.legacy_same_key, version)
                        } else {
                            stringResource(R.string.legacy_other_key, version)
                        },
                    fontSize = 14.sp,
                )
                if (!shizukuGranted) {
                    Text(
                        text = stringResource(R.string.legacy_needs_shizuku),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                if (legacy == LegacyMigration.Legacy.SAME_KEY) {
                    Button(
                        onClick = { moveFromLegacy() },
                        enabled = shizukuGranted && !migrating,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) {
                        Text(stringResource(if (migrating) R.string.legacy_moving else R.string.legacy_move_button))
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            context.packageManager.getLaunchIntentForPackage(LegacyMigration.LEGACY_PACKAGE)?.let {
                                context.startActivity(it)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) {
                        Text(stringResource(R.string.legacy_open_old))
                    }
                    Button(
                        onClick = {
                            migrating = true
                            scope.launch {
                                val removed =
                                    shizukuGranted && withContext(Dispatchers.IO) { LegacyMigration.uninstallLegacy(context) }
                                if (!removed) context.startActivity(LegacyMigration.uninstallIntent())
                                legacy = LegacyMigration.detect(context)
                                migrating = false
                            }
                        },
                        enabled = !migrating,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.legacy_remove_button))
                    }
                }
            }
            migrationMessage?.let {
                Text(text = it, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }

        HeaderText(text = stringResource(R.string.version))
        // Tapping the version 7 times shows the advanced settings on the SIM screens, like
        // Developer options in Android. The release link is its own button so taps can count.
        ClickablePropertyView(
            label = BuildConfig.VERSION_NAME,
            value =
                if (newerVersion.isNotEmpty()) {
                    stringResource(R.string.newer_version_available, newerVersion)
                } else {
                    stringResource(R.string.running_latest_version)
                },
        ) {
            val message =
                when (val tap = advancedTaps.tap(repo.advancedSettingsShown)) {
                    AdvancedTap.Counting -> null
                    is AdvancedTap.Remaining ->
                        context.resources.getQuantityString(R.plurals.advanced_taps_left, tap.left, tap.left)
                    AdvancedTap.Shown -> {
                        repo.advancedSettingsShown = true
                        context.getString(R.string.advanced_settings_now_shown)
                    }
                    AdvancedTap.AlreadyShown -> context.getString(R.string.advanced_settings_already_shown)
                }
            message?.let {
                advancedToast?.cancel()
                advancedToast = Toast.makeText(context, it, Toast.LENGTH_SHORT).also { toast -> toast.show() }
            }
        }
        if (newerVersion.isNotEmpty()) {
            TextButton(onClick = {
                val i = Intent(Intent.ACTION_VIEW)
                i.data = releaseUrl(newerVersion).toUri()
                context.startActivity(i, null)
            }) {
                Text(stringResource(R.string.open_release_page))
            }
        }
        HeaderText(text = stringResource(R.string.permissions_capabilities))
        BooleanPropertyView(label = stringResource(R.string.shizuku_service_running), toggled = shizukuEnabled)
        BooleanPropertyView(label = stringResource(R.string.shizuku_permission_granted), toggled = shizukuGranted)
        BooleanPropertyView(label = stringResource(R.string.sim_detected), toggled = subscriptions.isNotEmpty())
        BooleanPropertyView(label = stringResource(R.string.volte_supported_by_device), toggled = deviceIMSEnabled)

        for (sim in subscriptions) {
            // Three separate facts; null (not loaded yet or unreadable) renders as "Unknown".
            val status = voLteStatus[sim.subscriptionId] ?: VoLteStatus()
            HeaderText(text = stringResource(R.string.ims_status_for, sim.uniqueName))
            BooleanPropertyView(label = stringResource(R.string.volte_in_config), toggled = status.allowedByConfig)
            BooleanPropertyView(
                label = stringResource(R.string.ims_status),
                toggled = status.imsRegistered,
                trueLabel =
                    imsTechName(status.imsTech)?.let { stringResource(R.string.registered_over, it) }
                        ?: stringResource(R.string.registered),
                falseLabel = stringResource(R.string.unregistered),
            )
            ClickablePropertyView(label = stringResource(R.string.volte_calls), value = voLteCallsLabel(status.calls)?.let { stringResource(it) })
        }

        // The old Pixel IMS has its own section above while it is installed.
        val otherTools = conflicts.filter { it.packageName != LegacyMigration.LEGACY_PACKAGE || legacy == LegacyMigration.Legacy.NONE }
        if (otherTools.isNotEmpty()) {
            HeaderText(text = stringResource(R.string.conflicts_header))
            Text(
                text = stringResource(R.string.conflicts_intro),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.outline,
            )
            for (conflict in otherTools) {
                val description =
                    when {
                        conflict.activeOnSubscriptions.isNotEmpty() -> R.string.conflict_active
                        conflict.appliesAutomatically -> R.string.conflict_automatic
                        else -> R.string.conflict_manual
                    }
                // The label alone can be as vague as "Ims"; the package name says which app it is.
                ClickablePropertyView(label = "${conflict.label} (${conflict.packageName})", value = stringResource(description)) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${conflict.packageName}".toUri()),
                    )
                }
            }
        }

        // Only where the system has dynamic colors; below Android 12 the app palette is all there is.
        if (supportsDynamicColor(VERSION.SDK_INT)) {
            HeaderText(text = stringResource(R.string.appearance))
            BooleanPropertyView(
                label = stringResource(R.string.use_system_colors),
                toggled = useSystemColors,
            ) {
                onUseSystemColorsChange(!useSystemColors)
            }
            Text(
                text = stringResource(R.string.use_system_colors_hint),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.outline,
            )
        }

        HeaderText(text = stringResource(R.string.automation))
        BooleanPropertyView(
            label = stringResource(R.string.auto_apply_on_reboot),
            toggled = autoApplyEnabled,
        ) {
            autoApplyEnabled = !autoApplyEnabled
            repo.autoApplyEnabled = autoApplyEnabled
            if (autoApplyEnabled) requestNotifications()
        }
        if (autoApplyEnabled && !notificationsAllowed && VERSION.SDK_INT >= VERSION_CODES.TIRAMISU) {
            // Users who turned auto-apply on before 2.2.0 were never asked: ask here first.
            // After a refusal the system may not show the prompt again, so later taps open
            // the app's notification settings instead.
            ClickablePropertyView(
                label = stringResource(R.string.allow_notifications),
                value = stringResource(R.string.allow_notifications_hint),
            ) {
                if (!repo.notificationPermissionAsked) {
                    requestNotifications()
                } else {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                }
            }
        }
        StringPropertyView(
            label = stringResource(R.string.auto_apply_hint_label),
            value = stringResource(R.string.auto_apply_hint_value),
        )

        HeaderText(text = stringResource(R.string.settings_file_section))
        ClickablePropertyView(
            label = stringResource(R.string.export_settings),
            value = stringResource(R.string.export_settings_description),
        ) {
            exportLauncher.launch("pixel_ims_settings.json")
        }
        ClickablePropertyView(
            label = stringResource(R.string.import_settings),
            value = stringResource(R.string.import_settings_description),
        ) {
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }

        HeaderText(text = stringResource(R.string.boot_log_section))
        // Toolbar: Refresh / Copy / Clear
        Row(modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = { reloadBootLog() }) {
                Text(stringResource(R.string.boot_log_refresh))
            }
            TextButton(onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("boot_log", bootLogText))
                Toast.makeText(context, context.getString(R.string.boot_log_copied), Toast.LENGTH_SHORT).show()
            }) {
                Text(stringResource(R.string.boot_log_copy))
            }
            TextButton(onClick = {
                scope.launch {
                    bootLogText =
                        withContext(Dispatchers.IO) {
                            BootLog.clear(context)
                            BootLog.readNewestFirst(context)
                        }
                    Toast.makeText(context, context.getString(R.string.boot_log_cleared), Toast.LENGTH_SHORT).show()
                }
            }) {
                Text(stringResource(R.string.boot_log_clear))
            }
        }
        if (BuildConfig.DEBUG) {
            // Debug builds only: make a crash or an ANR to check the crash report card.
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { throw IllegalStateException("Test crash from the debug button") }) {
                    Text("Crash (debug)")
                }
                TextButton(onClick = { Thread.sleep(15_000) }) {
                    Text("ANR (debug)")
                }
            }
        }
        // Wrapped rather than scrolled sideways: the message is the part that matters, and
        // with horizontal scrolling it sat off-screen behind the timestamp and tag.
        Text(
            text = bootLogText,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dp(4f)),
        )
    }
}

/** Null renders as "Unknown". */
private fun voLteCallsLabel(calls: VoLteCalls): Int? =
    when (calls) {
        VoLteCalls.AVAILABLE -> R.string.volte_calls_available
        VoLteCalls.NO_VOICE -> R.string.volte_calls_no_voice
        VoLteCalls.IMS_ON_WIFI -> R.string.volte_calls_on_wifi
        VoLteCalls.IMS_ON_5G -> R.string.volte_calls_on_5g
        VoLteCalls.NOT_REGISTERED -> R.string.volte_calls_not_registered
        VoLteCalls.UNKNOWN -> null
    }
