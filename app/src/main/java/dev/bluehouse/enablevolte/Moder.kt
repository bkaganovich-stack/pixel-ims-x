package dev.bluehouse.enablevolte

import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.os.Build.VERSION_CODES
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.IInterface
import android.os.Looper
import android.os.RemoteException
import android.os.SystemClock
import android.os.TelephonyServiceManager
import android.telephony.CarrierConfigManager
import android.telephony.ServiceState
import android.telephony.SubscriptionInfo
import android.telephony.TelephonyFrameworkInitializer
import android.telephony.TelephonyManager
import android.telephony.ims.ProvisioningManager
import android.telephony.ims.feature.MmTelFeature
import android.telephony.ims.stub.ImsRegistrationImplBase
import android.util.Log
import android.widget.Toast
import androidx.annotation.RequiresApi
import com.android.internal.telephony.ICarrierConfigLoader
import com.android.internal.telephony.IPhoneSubInfo
import com.android.internal.telephony.ISub
import com.android.internal.telephony.ITelephony
import rikka.shizuku.ShizukuBinderWrapper
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Future

/**
 * Process-wide cache of the telephony Binder interfaces.
 *
 * Entries are dropped when their Binder dies (the phone process restarted, e.g. after
 * "Reset mobile network settings"), so the next call looks the service up again instead of
 * talking to a dead proxy until our process is killed. Every looked-up Binder is linked to
 * [onTelephonyDied]: without a death link the kernel never tells us, and isBinderAlive stays
 * true, since our process does not transact on the Binder itself (Shizuku does).
 * [ShizukuBinderWrapper.isBinderAlive] and linkToDeath act on the wrapped telephony Binder.
 */
object InterfaceCache {
    val cache = LiveInterfaceCache<IInterface> { it.asBinder().isBinderAlive }

    val onTelephonyDied =
        IBinder.DeathRecipient {
            Log.w("PixelIMS:InterfaceCache", "Telephony Binder died, dropping cached interfaces")
            cache.clear()
        }
}

/** Package name Shizuku calls are attributed to: they run as the shell uid. */
internal const val SHELL_PACKAGE = "com.android.shell"

/** Subscription database columns (SubscriptionManager.VOIMS_OPT_IN_STATUS / ENHANCED_4G_MODE_ENABLED). */
/** Long enough for a tap's carrier config writes to land and for ImsStack to load them. */
private const val IMS_RESTART_DELAY_MS = 2_000L

/** Shared by every [SubscriptionModer], so screens that build their own still coalesce. */
private val imsRestartCoalescer = ImsRestartCoalescer(IMS_RESTART_DELAY_MS)

/** Resets queued but not started, by subscription; shared for the same reason. */
private val pendingImsResets = PendingImsResets<Future<Unit>>()

private const val COLUMN_VOIMS_OPT_IN = "voims_opt_in_status"
private const val COLUMN_ENHANCED_4G_MODE = "volte_vt_enabled"

/** Subscription database column SubscriptionManager.CROSS_SIM_CALLING_ENABLED. */
private const val COLUMN_CROSS_SIM_CALLING = "cross_sim_calling_enabled"

/** How long [SubscriptionModer.applyAllSettings] waits for its write to read back, and how often it looks. */
private const val VERIFY_TIMEOUT_MS = 5_000L
private const val VERIFY_POLL_MS = 500L

private const val APPLY_TAG = "PixelIMS:Apply"

/** Values of [CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY]. */
const val CARRIER_NR_AVAILABILITY_NSA = 1
const val CARRIER_NR_AVAILABILITY_SA = 2

open class Moder {
    @Suppress("ktlint:standard:property-naming")
    val KEY_IMS_USER_AGENT = KEY_IMS_USER_AGENT_STRING

    protected inline fun <reified T : IInterface> loadCachedInterface(noinline interfaceLoader: () -> T): T =
        InterfaceCache.cache.getOrLoad(T::class.java.name, interfaceLoader) as T

    /**
     * Looks up a telephony service, links it to [InterfaceCache.onTelephonyDied] and wraps it
     * for Shizuku. Throws IllegalStateException, which callers already handle, while the phone
     * process is (re)starting and the service is not registered yet or already gone.
     */
    private fun telephonyService(
        name: String,
        lookup: (TelephonyServiceManager) -> IBinder?,
    ): ShizukuBinderWrapper {
        val binder =
            lookup(TelephonyFrameworkInitializer.getTelephonyServiceManager())
                ?: throw IllegalStateException("Telephony service $name is not available")
        try {
            binder.linkToDeath(InterfaceCache.onTelephonyDied, 0)
        } catch (e: RemoteException) {
            throw IllegalStateException("Telephony service $name died during lookup", e)
        }
        return ShizukuBinderWrapper(binder)
    }

    protected val carrierConfigLoader: ICarrierConfigLoader
        get() =
            ICarrierConfigLoader.Stub.asInterface(
                telephonyService("carrierConfigLoader") { it.carrierConfigServiceRegisterer.get() },
            )

    protected val telephony: ITelephony
        get() =
            ITelephony.Stub.asInterface(
                telephonyService("telephony") { it.telephonyServiceRegisterer.get() },
            )

    protected val phoneSubInfo: IPhoneSubInfo
        get() =
            IPhoneSubInfo.Stub.asInterface(
                telephonyService("phoneSubInfo") { it.phoneSubServiceRegisterer.get() },
            )

    protected val sub: ISub
        get() =
            ISub.Stub.asInterface(
                telephonyService("sub") { it.subscriptionServiceRegisterer.get() },
            )
}

class CarrierModer(
    private val context: Context,
) : Moder() {
    /** The SIM in slot [index], or null if there is none or it is satellite-only (NTN). */
    fun getActiveSubscriptionInfoForSimSlotIndex(index: Int): SubscriptionInfo? {
        val sub = this.loadCachedInterface { sub }
        return sub.getActiveSubscriptionInfoForSimSlotIndex(index, null, null)?.takeUnless { it.isNonTerrestrialOnly() }
    }

    /**
     * Active subscriptions without satellite-only (NTN) profiles. The one place the app,
     * [AutoApplyWorker] and export take their SIM list from, so none of them can write
     * settings into a satellite profile.
     */
    val subscriptions: List<SubscriptionInfo>
        get() = activeSubscriptions(onSkipped = null)

    /** Like [subscriptions], reporting the subId of every satellite-only profile it drops. */
    fun activeSubscriptions(onSkipped: ((Int) -> Unit)?): List<SubscriptionInfo> {
        val (kept, skipped) = partitionTerrestrial(allActiveSubscriptions) { it.isNonTerrestrialOnly() }
        onSkipped?.let { report -> skipped.forEach { report(it.subscriptionId) } }
        return kept
    }

    private val allActiveSubscriptions: List<SubscriptionInfo>
        get() {
            val sub = this.loadCachedInterface { sub }
            return try {
                sub.getActiveSubscriptionInfoList(null, null, true)
            } catch (e: NoSuchMethodError) {
                // FIXME: lift up reflect as soon as official source code releases
                val getActiveSubscriptionInfoListMethod =
                    sub.javaClass.getMethod(
                        "getActiveSubscriptionInfoList",
                        String::class.java,
                        String::class.java,
                        Boolean::class.java,
                    )
                (getActiveSubscriptionInfoListMethod.invoke(sub, null, null, false) as List<SubscriptionInfo>)
            }
        }

    val defaultSubId: Int
        get() {
            val sub = this.loadCachedInterface { sub }
            return sub.defaultSubId
        }

    val deviceSupportsIMS: Boolean
        get() {
            val res = Resources.getSystem()
            val volteConfigId = res.getIdentifier("config_device_volte_available", "bool", "android")
            return res.getBoolean(volteConfigId)
        }
}

class SubscriptionModer(
    private val context: Context,
    val subscriptionId: Int,
) : Moder() {
    @Suppress("ktlint:standard:property-naming")
    private val TAG = "CarrierModer"

    /** This SIM's whole carrier config, shared by the reads inside [withConfigSnapshot]. */
    private val configSnapshot =
        ScopedSnapshot {
            val loader = this.loadCachedInterface { carrierConfigLoader }
            loader.getConfigForSubIdWithFeature(subscriptionId, loader.defaultCarrierServicePackageName, "")
        }

    /**
     * Runs [block] with one fetch of the carrier config for all the config getters it calls
     * (two IPC calls instead of two per key). Only for reads: see [ScopedSnapshot].
     */
    fun <R> withConfigSnapshot(block: () -> R): R = configSnapshot.use(block)

    /**
     * Before the 2025-10 security patch the loader accepted overrideConfig from the shell
     * uid directly; from then on it has to come from our own uid holding the shell's
     * permissions, which is what [BrokerInstrumentation] provides.
     */
    private val useBroker: Boolean
        get() {
            val securityPatchDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(Build.VERSION.SECURITY_PATCH) ?: return false
            val cal = Calendar.getInstance().apply { time = securityPatchDate }
            return cal.get(Calendar.YEAR) > 2025 || (cal.get(Calendar.YEAR) == 2025 && cal.get(Calendar.MONTH) >= 9)
        }

    /**
     * Writes [bundle] (or clears our overrides when null). Runs on the [BrokerQueue] thread.
     *
     * Every write is stamped before and after: the loader answers it with
     * ACTION_CARRIER_CONFIG_CHANGED, and [CarrierConfigReceiver] must see that as our own
     * echo. Otherwise a toggle in the UI, or "Reset all settings", would queue
     * [AutoApplyWorker], which could write the saved settings back over it.
     */
    private fun writeConfigNow(bundle: Bundle?): BrokerResult {
        val repo = SettingsRepository(context)
        repo.lastAppliedAt = System.currentTimeMillis()
        return try {
            writeConfigUnstamped(bundle).also {
                if (it.ok) {
                    ImsResetTracker.noteConfigWrite(subscriptionId, SystemClock.elapsedRealtime())
                    noteSlotWrite(repo, cleared = bundle == null)
                }
            }
        } finally {
            repo.lastAppliedAt = System.currentTimeMillis()
        }
    }

    /**
     * Records which card this slot's overrides now belong to (see [shouldClearLeftovers]).
     * A clear forgets it. Best effort: an unreadable slot or ICCID leaves the record alone.
     */
    private fun noteSlotWrite(
        repo: SettingsRepository,
        cleared: Boolean,
    ) {
        try {
            val slot = simSlotIndex
            if (slot < 0) return
            if (cleared) {
                repo.noteSlotWrite(slot, null)
                return
            }
            val identity = simIdentityOrNull() ?: return
            repo.noteSlotWrite(slot, SlotWrite(identity, repo.currentBootId))
        } catch (e: Throwable) {
            Log.w(TAG, "could not record the slot write for subId $subscriptionId", e)
        }
    }

    private fun writeConfigUnstamped(bundle: Bundle?): BrokerResult {
        if (useBroker) {
            val args = if (bundle != null) Bundle(bundle) else Bundle().apply { putBoolean(ARG_CLEAR, true) }
            args.putInt(ARG_SUB_ID, subscriptionId)
            return BrokerQueue.runBroker(context, args)
        }
        return try {
            val iCclInstance = this.loadCachedInterface { carrierConfigLoader }
            iCclInstance.overrideConfig(subscriptionId, bundle?.let { toPersistableBundle(it) }, false)
            BrokerResult.OK
        } catch (e: Throwable) {
            Log.e(TAG, "overrideConfig failed", e)
            BrokerResult(false, "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /**
     * The only place that calls ITelephony.resetIms. Waits first, on the [BrokerQueue]
     * thread, for as long as [resetWaitMs] says (at most [MIN_IMS_RESET_INTERVAL_MS]), so no
     * path can reset a slot twice in quick succession. [beforeReset] runs after the wait,
     * right before the reset. Returns the part of the wait caused by an earlier reset (not the
     * short settle after a config write), for the boot log.
     *
     * [mayReset] is asked last, after the wait: if it says no, nothing is reset and the
     * result is null. Only [AutoApplyWorker] passes one, to keep off a call; what the user
     * starts always resets.
     */
    private fun resetImsNow(
        mayReset: () -> Boolean = { true },
        beforeReset: () -> Unit = {},
    ): Long? {
        val telephony = this.loadCachedInterface { telephony }
        val sub = this.loadCachedInterface { sub }
        val slot = sub.getSlotIndex(this.subscriptionId)
        val repo = SettingsRepository(context)
        val stored =
            try {
                repo.loadLastImsReset(slot)
            } catch (e: Throwable) {
                null
            }
        val state = ImsResetTracker.state(slot, subscriptionId, stored)
        val start = SystemClock.elapsedRealtime()
        val wait = resetWaitMs(start, state)
        val waitForReset = resetWaitMs(start, state.copy(lastConfigWriteElapsed = null))
        if (wait > 0) {
            Log.i(TAG, "resetIms slot=$slot waited $wait ms")
            Thread.sleep(wait)
        }
        beforeReset()
        if (!mayReset()) {
            Log.i(TAG, "resetIms slot=$slot held back")
            return null
        }
        telephony.resetIms(slot)
        val now = SystemClock.elapsedRealtime()
        ImsResetTracker.noteReset(slot, now)
        try {
            repo.saveLastImsReset(slot, now)
            repo.clearPendingImsRestart(slot)
        } catch (e: Throwable) {
            Log.w(TAG, "could not save the IMS reset time", e)
        }
        return waitForReset
    }

    /**
     * Queues work that is not an IMS reset. A reset already waiting in the queue runs before
     * it, so it must not absorb a reset requested after it; see [PendingImsResets].
     */
    private fun <T> submitWork(task: () -> T): Future<T> = pendingImsResets.queueWork(subscriptionId) { BrokerQueue.submit(task) }

    /** Shows a failed write to the user; the toggle they just flipped did not take effect. */
    private fun toastIfFailed(result: BrokerResult) {
        if (result.ok) return
        Log.w(TAG, "carrier config write failed: ${result.error}")
        Handler(Looper.getMainLooper()).post {
            Toast
                .makeText(
                    context.applicationContext,
                    context.getString(R.string.apply_failed, result.error ?: ""),
                    Toast.LENGTH_LONG,
                ).show()
        }
    }

    /**
     * For an [applyAllSettings] the user started: writes what changed and what did not take
     * to the log on the home screen, and says so in a toast if any key did not take.
     */
    fun reportApply(
        slot: Int,
        result: BrokerResult,
    ) {
        if (!result.ok) return
        applyResultLines(slot, result.changed, result.mismatched).forEach { BootLog.append(context, APPLY_TAG, it) }
        if (result.mismatched.isEmpty()) return
        Handler(Looper.getMainLooper()).post {
            Toast
                .makeText(
                    context.applicationContext,
                    context.getString(R.string.settings_not_accepted, result.mismatched.size),
                    Toast.LENGTH_LONG,
                ).show()
        }
    }

    private fun overrideConfig(bundle: Bundle?): Future<BrokerResult> =
        submitWork { writeConfigNow(bundle).also { toastIfFailed(it) } }

    private fun publishBundle(fn: (Bundle) -> Unit): Future<BrokerResult> {
        val overrideBundle = Bundle()
        fn(overrideBundle)
        return this.overrideConfig(overrideBundle)
    }

    /** Queues the write; the returned future says whether it took (the tiles wait on it). */
    fun updateCarrierConfig(
        key: String,
        value: Boolean,
    ): Future<BrokerResult> {
        Log.d(TAG, "Setting $key to $value")
        return publishBundle { it.putBoolean(key, value) }
    }

    fun updateCarrierConfig(
        key: String,
        value: String,
    ) {
        Log.d(TAG, "Setting $key to $value")
        publishBundle { it.putString(key, value) }
    }

    fun updateCarrierConfig(
        key: String,
        value: Int,
    ) {
        Log.d(TAG, "Setting $key to $value")
        publishBundle { it.putInt(key, value) }
    }

    fun updateCarrierConfig(
        key: String,
        value: Long,
    ) {
        Log.d(TAG, "Setting $key to $value")
        publishBundle { it.putLong(key, value) }
    }

    fun updateCarrierConfig(
        key: String,
        value: IntArray,
    ) {
        Log.d(TAG, "Setting $key to $value")
        publishBundle { it.putIntArray(key, value) }
    }

    fun updateCarrierConfig(
        key: String,
        value: BooleanArray,
    ) {
        Log.d(TAG, "Setting $key to $value")
        publishBundle { it.putBooleanArray(key, value) }
    }

    fun updateCarrierConfig(
        key: String,
        value: Array<String>,
    ) {
        Log.d(TAG, "Setting $key to $value")
        publishBundle { it.putStringArray(key, value) }
    }

    fun updateCarrierConfig(
        key: String,
        value: LongArray,
    ) {
        Log.d(TAG, "Setting $key to $value")
        publishBundle { it.putLongArray(key, value) }
    }

    fun clearCarrierConfig(): Future<BrokerResult> = this.overrideConfig(null)

    /**
     * Writes the keys [buildImsExtras] derives from [settings] in one override, then restarts
     * IMS through [scheduleImsRestart]. Keys the settings leave unmanaged are not touched; a
     * value written earlier in this boot stays until "Reset all settings" or a reboot.
     */
    fun applyImsExtras(settings: SubscriptionSettings) {
        val extras = buildImsExtras(settings, Build.VERSION.SDK_INT)
        if (extras.isEmpty()) return
        Log.d(TAG, "Setting IMS extras $extras")
        publishBundle { putImsExtras(it, extras) }
        scheduleImsRestart()
    }

    /**
     * Restarts IMS once, [IMS_RESTART_DELAY_MS] after the last call for this subscription.
     * Use it from switches that write more than once per tap or may be flipped quickly; see
     * [ImsRestartCoalescer] for why back-to-back resets break SMS over IMS on ImsStack.
     */
    fun scheduleImsRestart() {
        imsRestartCoalescer.schedule(subscriptionId) { restartIMSRegistration() }
    }

    /**
     * Sets [CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY]. Turning SA off
     * leaves NSA in place rather than emptying the array, which is what stock Pixel
     * carrier configs ship and avoids disabling 5G outright.
     */
    fun updateNRAvailabilities(saEnabled: Boolean) {
        Log.d(TAG, "Setting NR availabilities, SA=$saEnabled")
        this.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY, nrAvailabilities(saEnabled))
    }

    /**
     * Queued behind any pending carrier config write, so a reset requested right after a
     * toggle re-registers IMS with the new config rather than the old one. If a reset for
     * this SIM is already queued with no work behind it, returns that one instead of
     * queueing a second; the reset itself keeps its distance from the last one.
     */
    fun restartIMSRegistration(): Future<Unit> {
        val request =
            pendingImsResets.request(subscriptionId) { started ->
                BrokerQueue.submit {
                    // Requests made while this reset waits out the gate join it; only once
                    // it is about to reset does a new request queue another.
                    try {
                        resetImsNow(beforeReset = started)
                    } catch (e: Throwable) {
                        Log.e(TAG, "resetIms failed", e)
                    } finally {
                        started()
                    }
                    Unit
                }
            }
        if (request.joined) Log.i(TAG, "resetIms subId=$subscriptionId joined pending")
        return request.future
    }

    /**
     * An IMS reset that [mayReset] can still hold back right before it happens; the future
     * says whether IMS was reset. Never shared with [restartIMSRegistration]: a reset the
     * user asked for must not join one that may be held back.
     */
    fun restartIMSIf(mayReset: () -> Boolean): Future<Boolean> =
        submitWork {
            try {
                resetImsNow(mayReset) != null
            } catch (e: Throwable) {
                Log.e(TAG, "resetIms failed", e)
                false
            }
        }

    /**
     * Applies all settings from [settings] in a single carrier config override call and,
     * once that write is confirmed, restarts IMS registration. The returned future completes
     * with the write's real outcome; [AutoApplyWorker] retries on failure. [mayReset]: see
     * [resetImsNow]; a reset it holds back is reported as [BrokerResult.resetDeferred].
     */
    fun applyAllSettings(
        settings: SubscriptionSettings,
        mayReset: () -> Boolean = { true },
    ): Future<BrokerResult> {
        Log.d(TAG, "applyAllSettings for subId=$subscriptionId")
        val bundle = Bundle()
        putImsExtras(bundle, buildSettingsConfig(settings, Build.VERSION.SDK_INT))

        return submitWork {
            val wanted = bundle.toValueMap()
            val before =
                try {
                    readConfig(wanted.keys)
                } catch (e: Throwable) {
                    Log.w(TAG, "could not read the config before applying", e)
                    null
                }
            var result = writeConfigNow(bundle)
            if (result.ok) {
                // Before the IMS reset, so the reset still follows the write directly and the
                // registration check in AutoApplyWorker sees the drop it waits for.
                result =
                    result.copy(
                        changed = before?.let { changedKeys(it, wanted) } ?: emptyList(),
                        mismatched = verifyWrite(before ?: emptyMap(), wanted),
                    )
            }
            if (result.ok && Build.VERSION.SDK_INT >= VERSION_CODES.TIRAMISU && settings.crossSIMEnabled) {
                // Never written as false here: a SIM the user left alone keeps whatever
                // the system or the user chose for it.
                try {
                    writeCrossSimUserFlag(true)
                } catch (e: Throwable) {
                    // The carrier config did land; failing the apply would only make
                    // AutoApplyWorker retry a write the platform keeps refusing.
                    Log.e(TAG, "backup calling user flag write failed", e)
                }
            }
            if (result.ok) {
                try {
                    val waited = resetImsNow(mayReset)
                    result = result.copy(resetWaitMs = waited ?: 0, resetDeferred = waited == null)
                } catch (e: Throwable) {
                    // The config is in place; a failed reset only delays re-registration.
                    Log.e(TAG, "resetIms after apply failed", e)
                }
            }
            result
        }
    }

    /** Live values of [keys] in this subscription's carrier config. */
    private fun readConfig(keys: Collection<String>): Map<String, Any?> {
        val loader = this.loadCachedInterface { carrierConfigLoader }
        val config = loader.getConfigForSubIdWithFeature(subscriptionId, loader.defaultCarrierServicePackageName, "")
        @Suppress("DEPRECATION")
        return keys.associateWith { config.get(it) }
    }

    /**
     * Reads the written keys back until they all match or [VERIFY_TIMEOUT_MS] has passed: the
     * loader updates its config shortly after overrideConfig returns, not at once. Returns
     * the keys that still differ. Never fails the write: a key the platform keeps refusing
     * would otherwise make AutoApplyWorker retry forever. Runs on the [BrokerQueue] thread.
     */
    private fun verifyWrite(
        before: Map<String, Any?>,
        wanted: Map<String, Any?>,
    ): List<KeyChange> {
        val deadline = System.currentTimeMillis() + VERIFY_TIMEOUT_MS
        while (true) {
            val mismatched =
                try {
                    diffConfig(before, wanted, readConfig(wanted.keys))
                } catch (e: Throwable) {
                    Log.w(TAG, "could not read the config back, not verified", e)
                    return emptyList()
                }
            if (mismatched.isEmpty() || System.currentTimeMillis() >= deadline) return mismatched
            Thread.sleep(VERIFY_POLL_MS)
        }
    }

    /**
     * Whether the live carrier config already matches [settings].
     *
     * Used to skip a redundant apply on boot. That matters beyond saving an IPC:
     * [applyAllSettings] ends with [restartIMSRegistration], so re-applying an identical
     * config would drop and re-register IMS on every single boot for no reason.
     *
     * Returns false if anything cannot be read — better a redundant apply than a silent skip.
     */
    fun matchesSettings(settings: SubscriptionSettings): Boolean =
        try {
            withConfigSnapshot { configMatches(settings) }
        } catch (e: Throwable) {
            Log.d(TAG, "matchesSettings: could not read config, assuming mismatch", e)
            false
        }

    /** For the log: everything but the per-SIM backup calling flag is as [settings] say. */
    fun onlyBackupCallingFlagDiffers(settings: SubscriptionSettings): Boolean =
        try {
            settings.crossSIMEnabled &&
                isCrossSimUserFlagEnabled == false &&
                withConfigSnapshot { configMatches(settings, checkUserFlag = false) }
        } catch (e: Throwable) {
            false
        }

    private fun configMatches(
        settings: SubscriptionSettings,
        checkUserFlag: Boolean = true,
    ): Boolean {
        val vonrMatches =
            Build.VERSION.SDK_INT < VERSION_CODES.UPSIDE_DOWN_CAKE ||
                isVoNrConfigEnabled == settings.voNREnabled
        val nrMatches =
            Build.VERSION.SDK_INT < VERSION_CODES.S ||
                isNRConfigEnabled == settings.nrSAEnabled
        // The phone process can put the per-SIM flag back to 0 on its own, so a boot
        // where only that flag drifted still needs an apply.
        val crossSimMatches =
            Build.VERSION.SDK_INT < VERSION_CODES.TIRAMISU ||
                (
                    isCrossSIMConfigEnabled == settings.crossSIMEnabled &&
                        (!checkUserFlag || !settings.crossSIMEnabled || isCrossSimUserFlagEnabled != false)
                )

        return isVoLteConfigEnabled == settings.voLTEEnabled &&
            vonrMatches &&
            nrMatches &&
            crossSimMatches &&
            isVoWifiConfigEnabled == settings.voWiFiEnabled &&
            isVoWifiWhileRoamingEnabled == settings.voWiFiEnabledWhileRoaming &&
            isVtConfigEnabled == settings.vtEnabled &&
            supportWfcWifiOnly == settings.supportWfcWifiOnly &&
            ssOverUtEnabled == settings.ssOverUtEnabled &&
            ssOverCDMAEnabled == settings.ssOverCDMAEnabled &&
            is4GPlusEnabled == settings.is4GPlusEnabled &&
            wfcSpnFormatIndex == settings.wfcSpnFormatIndex &&
            imsExtrasMatch(buildImsExtras(settings, Build.VERSION.SDK_INT)) { getValue(it) }
    }

    // ── Backup calling (cross-SIM calling) ───────────────────────────────────
    //
    // Backup calling needs two things: the carrier config gate
    // (carrier_cross_sim_ims_available_bool) and a per-subscription user flag, column
    // cross_sim_calling_enabled of the subscription database (issue #6). There is no switch
    // for the flag in the system settings: CrossSimCallingViewModel writes it there, from
    // "Automatic data switching", each time a SIM page opens. With that switch off
    // it goes back to 0 on every SIM, whatever this app wrote (seen on a Pixel 11,
    // Android 17, 2026-12-15); see BackupCallingStatus.

    /** The per-SIM user flag, or null when the platform refuses to tell. */
    val isCrossSimUserFlagEnabled: Boolean?
        get() =
            try {
                this.loadCachedInterface { telephony }.isCrossSimCallingEnabledByUser(subscriptionId)
            } catch (e: Throwable) {
                Log.w(TAG, "isCrossSimCallingEnabledByUser failed", e)
                try {
                    rawSubscriptionProperty(COLUMN_CROSS_SIM_CALLING)?.let { it == 1 }
                } catch (e2: Throwable) {
                    null
                }
            }

    /**
     * Sets the per-SIM backup calling flag. Goes through ITelephony first, which also tells
     * the IMS stack about the change; writes the database column directly only if that call
     * is refused. Throws if the flag still reads back wrong. Runs on the [BrokerQueue] thread.
     */
    private fun writeCrossSimUserFlag(enabled: Boolean) {
        // Remember the SIM's own value once, so "Reset all settings" can put it back.
        try {
            val repo = SettingsRepository(context)
            val identity = simIdentity()
            if (repo.loadCrossSimBackup(identity) == null) {
                repo.saveCrossSimBackup(identity, isCrossSimUserFlagEnabled?.let { if (it) 1 else 0 } ?: -1)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "could not back up the backup calling flag", e)
        }
        writeCrossSimUserFlagRaw(enabled)
    }

    private fun writeCrossSimUserFlagRaw(enabled: Boolean) {
        try {
            this.loadCachedInterface { telephony }.setCrossSimCallingEnabled(subscriptionId, enabled)
        } catch (e: Throwable) {
            Log.w(TAG, "setCrossSimCallingEnabled refused, writing the subscription column", e)
            writeSubscriptionProperty(COLUMN_CROSS_SIM_CALLING, if (enabled) 1 else 0)
        }
        val now = isCrossSimUserFlagEnabled
        check(now == null || now == enabled) { "cross_sim_calling_enabled did not change" }
    }

    /**
     * Turns backup calling on or off for this SIM: both carrier config keys in one write,
     * then the per-SIM user flag, then an IMS restart so registration picks it up.
     */
    @RequiresApi(VERSION_CODES.TIRAMISU)
    fun setBackupCalling(enabled: Boolean): Future<BrokerResult> =
        submitWork {
            val bundle =
                Bundle().apply {
                    putBoolean(CarrierConfigManager.KEY_CARRIER_CROSS_SIM_IMS_AVAILABLE_BOOL, enabled)
                    putBoolean(CarrierConfigManager.KEY_ENABLE_CROSS_SIM_CALLING_ON_OPPORTUNISTIC_DATA_BOOL, enabled)
                }
            var result = writeConfigNow(bundle)
            if (result.ok) {
                result =
                    try {
                        writeCrossSimUserFlag(enabled)
                        BrokerResult.OK
                    } catch (e: Throwable) {
                        Log.e(TAG, "setBackupCalling($enabled): user flag write failed", e)
                        BrokerResult(false, "${e.javaClass.simpleName}: ${e.message}")
                    }
                try {
                    resetImsNow()
                } catch (e: Throwable) {
                    Log.e(TAG, "resetIms after backup calling change failed", e)
                }
            }
            result.also { toastIfFailed(it) }
        }

    /**
     * Puts the backup calling user flag back to what it was before this app first wrote it.
     * Does nothing for a SIM we never changed, or whose original value could not be read.
     */
    fun restoreBackupCallingFlag(repo: SettingsRepository): Future<BrokerResult> =
        submitWork {
            try {
                val identity = simIdentity()
                val original = repo.loadCrossSimBackup(identity) ?: return@submitWork BrokerResult.OK
                if (original == 0 || original == 1) writeCrossSimUserFlagRaw(original == 1)
                repo.clearCrossSimBackup(identity)
                BrokerResult.OK
            } catch (e: Throwable) {
                Log.e(TAG, "restoreBackupCallingFlag failed", e)
                BrokerResult(false, "${e.javaClass.simpleName}: ${e.message}")
            }.also { toastIfFailed(it) }
        }

    /** See [combineAutoDataSwitch]; null when the platform refuses to tell. */
    fun autoDataSwitch(activeSubIds: List<Int>): Boolean? =
        try {
            val telephony = this.loadCachedInterface { telephony }
            val policies =
                activeSubIds.associateWith { subId ->
                    try {
                        telephony.isMobileDataPolicyEnabled(subId, TelephonyManager.MOBILE_DATA_POLICY_AUTO_DATA_SWITCH)
                    } catch (e: Throwable) {
                        Log.w(TAG, "isMobileDataPolicyEnabled failed", e)
                        null
                    }
                }
            combineAutoDataSwitch(policies, this.loadCachedInterface { sub }.defaultDataSubId)
        } catch (e: Throwable) {
            Log.w(TAG, "auto data switch unreadable", e)
            null
        }

    // ── Radio state, read for the 5G diagnostics ─────────────────────────────
    // Each returns null when the platform refuses or lacks the call, so one missing
    // piece of information degrades a single check rather than the whole screen.

    /** Network types allowed for [reason] (TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_*). */
    fun allowedNetworkTypes(reason: Int): Long? =
        try {
            this.loadCachedInterface { telephony }.getAllowedNetworkTypesForReason(subscriptionId, reason)
        } catch (e: Throwable) {
            Log.w(TAG, "getAllowedNetworkTypesForReason($reason) failed", e)
            null
        }

    /** Radio access family the modem reports for this SIM's slot (network-type bitmask). */
    val radioAccessFamily: Int?
        get() =
            try {
                this.loadCachedInterface { telephony }.getRadioAccessFamily(simSlotIndex, SHELL_PACKAGE)
            } catch (e: Throwable) {
                Log.w(TAG, "getRadioAccessFamily failed", e)
                null
            }

    /**
     * Current service state. Asked for with location included, because the serving cell's
     * band lives in the cell identity; falls back to the location-free state if refused.
     */
    val serviceState: ServiceState?
        get() {
            val telephony = this.loadCachedInterface { telephony }
            val slot = simSlotIndex
            return try {
                telephony.getServiceStateForSlot(slot, false, false, SHELL_PACKAGE, null)
            } catch (e: Throwable) {
                try {
                    telephony.getServiceStateForSlot(slot, true, true, SHELL_PACKAGE, null)
                } catch (e2: Throwable) {
                    Log.w(TAG, "getServiceStateForSlot failed", e2)
                    null
                }
            }
        }

    val isDefaultDataSubscription: Boolean?
        get() =
            try {
                this.loadCachedInterface { sub }.defaultDataSubId == subscriptionId
            } catch (e: Throwable) {
                null
            }

    /** ImsRegistrationImplBase.REGISTRATION_TECH_*, or null when unknown. */
    val imsRegistrationTech: Int?
        get() =
            try {
                this.loadCachedInterface { telephony }.getImsRegTechnologyForMmTel(subscriptionId)
            } catch (e: Throwable) {
                null
            }

    /**
     * Whether MMTEL voice is available over LTE right now, or null when unreadable. False also
     * while IMS is registered over Wi-Fi: the platform answers for the current transport only.
     */
    val isVoiceOverLteAvailable: Boolean?
        get() =
            try {
                this.loadCachedInterface { telephony }.isAvailable(
                    subscriptionId,
                    MmTelFeature.MmTelCapabilities.CAPABILITY_TYPE_VOICE,
                    ImsRegistrationImplBase.REGISTRATION_TECH_LTE,
                )
            } catch (e: Throwable) {
                Log.w(TAG, "isAvailable(voice, LTE) failed", e)
                null
            }

    /** Carrier config, IMS registration and voice over LTE, each read on its own. */
    fun readVoLteStatus(): VoLteStatus =
        VoLteStatus(
            allowedByConfig =
                try {
                    isVoLteConfigEnabled
                } catch (e: Exception) {
                    Log.w(TAG, "VoLTE config unreadable", e)
                    null
                },
            imsRegistered =
                try {
                    isIMSRegistered
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "IMS registration unreadable", e)
                    null
                },
            imsTech = imsRegistrationTech,
            voiceOverLte = isVoiceOverLteAvailable,
        )

    // ── Persistent VoLTE (VoIMS opt-in) ──────────────────────────────────────
    //
    // Carrier config overrides are held in memory and vanish on reboot. The VoIMS opt-in
    // flag is not: it is a column of the subscription database, and
    // ImsManager.isVolteEnabledByPlatform() returns true for it before it even looks at
    // carrier_volte_available_bool. So with it set, the framework offers VoLTE as soon as
    // the phone boots, without waiting for Shizuku. The IMS service has to agree, and AOSP
    // ImsStack (Pixel 11) does not, see [PersistentVoLteSupport]. It covers VoLTE only; VoNR,
    // VoWiFi and 5G SA still come from the carrier config overrides.

    private fun rawSubscriptionProperty(column: String): Int? =
        this
            .loadCachedInterface { sub }
            .getSubscriptionProperty(subscriptionId, column, SHELL_PACKAGE, null)
            ?.toIntOrNull()

    private fun writeSubscriptionProperty(
        column: String,
        value: Int,
    ) {
        this.loadCachedInterface { sub }.setSubscriptionProperty(subscriptionId, column, value.toString())
    }

    private fun writeVoImsOptIn(enabled: Boolean) {
        val value = if (enabled) ProvisioningManager.PROVISIONING_VALUE_ENABLED else ProvisioningManager.PROVISIONING_VALUE_DISABLED
        val status =
            this
                .loadCachedInterface { telephony }
                .setImsProvisioningInt(subscriptionId, ProvisioningManager.KEY_VOIMS_OPT_IN_STATUS, value)
        // ImsConfigImplBase.CONFIG_RESULT_SUCCESS; returning without an exception is not enough.
        check(status == 0) { "setImsProvisioningInt returned $status" }
    }

    /** Whether VoLTE is kept on across reboots by the VoIMS opt-in flag. */
    val isVoImsOptInEnabled: Boolean
        @RequiresApi(VERSION_CODES.S)
        get() =
            this
                .loadCachedInterface { telephony }
                .getImsProvisioningInt(subscriptionId, ProvisioningManager.KEY_VOIMS_OPT_IN_STATUS) ==
                ProvisioningManager.PROVISIONING_VALUE_ENABLED

    /** SHA-256 of the ICCID, so a saved backup is never restored onto a different SIM. */
    private fun simIdentity(): String {
        val info =
            this.loadCachedInterface { sub }.getActiveSubscriptionInfo(subscriptionId, SHELL_PACKAGE, null)
                ?: error("subscription $subscriptionId is not active")
        val iccId = info.iccId?.takeIf { it.isNotBlank() } ?: error("ICCID unavailable")
        return MessageDigest
            .getInstance("SHA-256")
            .digest(iccId.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    /**
     * Like [simIdentity], or null when the ICCID cannot be read or the subscription is not
     * active. Used for SIM binding, which falls back to the slot rather than failing.
     */
    internal fun simIdentityOrNull(): String? =
        try {
            simIdentity()
        } catch (e: Throwable) {
            Log.w(TAG, "SIM identity unavailable for subId $subscriptionId", e)
            null
        }

    /**
     * Turns persistent VoLTE on or off for this SIM.
     *
     * On: remembers the SIM's original opt-in and "4G calling" values (once, per ICCID),
     * sets the opt-in and switches the user-facing VoLTE setting on — the opt-in alone
     * leaves VoLTE off if that switch is off.
     * Off: clears the opt-in (back to "follow the carrier" if that is how it started) and
     * restores the original "4G calling" switch, except where the opt-in does nothing.
     * On an IMS stack that ignores the opt-in, switching it on writes nothing and returns
     * [BrokerResult.UNSUPPORTED].
     */
    fun setPersistentVoLTE(
        enabled: Boolean,
        repo: SettingsRepository,
    ): Future<BrokerResult> =
        submitWork {
            if (enabled && optInHasNoEffect) return@submitWork BrokerResult.UNSUPPORTED
            try {
                val identity = simIdentity()
                if (enabled) {
                    if (repo.loadOptInBackup(identity) == null) {
                        repo.saveOptInBackup(
                            identity,
                            OptInBackup(
                                optIn = rawSubscriptionProperty(COLUMN_VOIMS_OPT_IN) ?: -1,
                                enhanced4gMode = rawSubscriptionProperty(COLUMN_ENHANCED_4G_MODE) ?: -1,
                            ),
                        )
                    }
                    writeVoImsOptIn(true)
                    this.loadCachedInterface { telephony }.setAdvancedCallingSettingEnabled(subscriptionId, true)
                } else {
                    val backup = repo.loadOptInBackup(identity)
                    writeVoImsOptIn(false)
                    // The provisioning call only takes 0/1; "-1, follow the carrier" has to
                    // be written straight to the subscription database afterwards.
                    if (backup?.optIn == -1) writeSubscriptionProperty(COLUMN_VOIMS_OPT_IN, -1)
                    // Where the opt-in does nothing, turning it off must not touch working VoLTE.
                    if (!optInHasNoEffect) {
                        backup?.let { writeSubscriptionProperty(COLUMN_ENHANCED_4G_MODE, it.enhanced4gMode) }
                    }
                    repo.clearOptInBackup(identity)
                }
                check(isVoImsOptInEnabled == enabled) { "VoIMS opt-in did not change" }
                BrokerResult.OK
            } catch (e: Throwable) {
                Log.e(TAG, "setPersistentVoLTE($enabled) failed", e)
                BrokerResult(false, "${e.javaClass.simpleName}: ${e.message}")
            }.also { toastIfFailed(it) }
        }

    private val optInHasNoEffect: Boolean
        get() = ImsStackDetector.get(context).persistentVoLteSupport == PersistentVoLteSupport.UNSUPPORTED

    /** Whether [restoreOriginalOptIn] has a value to put back. Reads the ICCID over Binder. */
    fun canRestoreOriginalOptIn(repo: SettingsRepository): Boolean =
        simIdentityOrNull()?.let { optInToRestore(repo.loadOptInBackup(it)) } != null

    /**
     * Puts back the opt-in value this SIM had before this app first changed it, on the user's
     * request, where the opt-in has no effect on calls.
     *
     * "4G calling" stays as it is: its original value may be off, which would also switch off
     * the VoLTE our override gives. The backup stays too, for [restorePersistentVoLTE].
     */
    @RequiresApi(VERSION_CODES.S)
    fun restoreOriginalOptIn(repo: SettingsRepository): Future<BrokerResult> =
        submitWork {
            try {
                val original = optInToRestore(repo.loadOptInBackup(simIdentity())) ?: error("no original value saved for this SIM")
                writeVoImsOptIn(false)
                if (original == -1) writeSubscriptionProperty(COLUMN_VOIMS_OPT_IN, -1)
                check(!isVoImsOptInEnabled) { "VoIMS opt-in did not change" }
                BrokerResult.OK
            } catch (e: Throwable) {
                Log.e(TAG, "restoreOriginalOptIn failed", e)
                BrokerResult(false, "${e.javaClass.simpleName}: ${e.message}")
            }.also { toastIfFailed(it) }
        }

    /**
     * Puts the opt-in and "4G calling" values back exactly as they were before this app
     * first touched them. Does nothing for a SIM we never changed, so it never undoes an
     * opt-in another tool (or the carrier) set.
     */
    fun restorePersistentVoLTE(repo: SettingsRepository): Future<BrokerResult> =
        submitWork {
            try {
                val identity = simIdentity()
                val backup = repo.loadOptInBackup(identity) ?: return@submitWork BrokerResult.OK
                writeVoImsOptIn(backup.optIn == ProvisioningManager.PROVISIONING_VALUE_ENABLED)
                if (backup.optIn == -1) writeSubscriptionProperty(COLUMN_VOIMS_OPT_IN, -1)
                writeSubscriptionProperty(COLUMN_ENHANCED_4G_MODE, backup.enhanced4gMode)
                repo.clearOptInBackup(identity)
                BrokerResult.OK
            } catch (e: Throwable) {
                Log.e(TAG, "restorePersistentVoLTE failed", e)
                BrokerResult(false, "${e.javaClass.simpleName}: ${e.message}")
            }.also { toastIfFailed(it) }
        }

    fun getStringValue(key: String): String? {
        Log.d(TAG, "Resolving string value of key $key")
        val subscriptionId = this.subscriptionId
        if (subscriptionId < 0) {
            return ""
        }
        val config = configSnapshot.get()
        return config.getString(key)
    }

    fun getBooleanValue(key: String): Boolean {
        Log.d(TAG, "Resolving boolean value of key $key")
        val subscriptionId = this.subscriptionId
        if (subscriptionId < 0) {
            return false
        }
        val config = configSnapshot.get()
        return config.getBoolean(key)
    }

    fun getIntValue(key: String): Int {
        Log.d(TAG, "Resolving integer value of key $key")
        val subscriptionId = this.subscriptionId
        if (subscriptionId < 0) {
            return -1
        }
        val config = configSnapshot.get()
        return config.getInt(key)
    }

    fun getLongValue(key: String): Long {
        Log.d(TAG, "Resolving long value of key $key")
        val subscriptionId = this.subscriptionId
        if (subscriptionId < 0) {
            return -1
        }
        val config = configSnapshot.get()
        return config.getLong(key)
    }

    fun getBooleanArrayValue(key: String): BooleanArray {
        Log.d(TAG, "Resolving boolean array value of key $key")
        val subscriptionId = this.subscriptionId
        if (subscriptionId < 0) {
            return booleanArrayOf()
        }
        val config = configSnapshot.get()
        return config.getBooleanArray(key) ?: BooleanArray(0)
    }

    fun getIntArrayValue(key: String): IntArray {
        Log.d(TAG, "Resolving integer value of key $key")
        val subscriptionId = this.subscriptionId
        if (subscriptionId < 0) {
            return intArrayOf()
        }
        val config = configSnapshot.get()
        return config.getIntArray(key) ?: IntArray(0)
    }

    fun getLongArrayValue(key: String): LongArray {
        Log.d(TAG, "Resolving long array value of key $key")
        val subscriptionId = this.subscriptionId
        if (subscriptionId < 0) {
            return longArrayOf()
        }
        val config = configSnapshot.get()
        return config.getLongArray(key) ?: LongArray(0)
    }

    fun getStringArrayValue(key: String): Array<String> {
        Log.d(TAG, "Resolving string array value of key $key")
        val subscriptionId = this.subscriptionId
        if (subscriptionId < 0) {
            return arrayOf()
        }
        val config = configSnapshot.get()
        return config.getStringArray(key) ?: emptyArray()
    }

    fun getValue(key: String): Any? {
        Log.d(TAG, "Resolving value of key $key")
        val subscriptionId = this.subscriptionId
        if (subscriptionId < 0) {
            return null
        }
        val config = configSnapshot.get()
        return config.get(key)
    }

    val simSlotIndex: Int
        get() = this.loadCachedInterface { sub }.getSlotIndex(subscriptionId)

    val isVoLteConfigEnabled: Boolean
        get() = this.getBooleanValue(CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL)

    val isVoNrConfigEnabled: Boolean
        @RequiresApi(VERSION_CODES.UPSIDE_DOWN_CAKE)
        get() =
            this.getBooleanValue(CarrierConfigManager.KEY_VONR_ENABLED_BOOL) &&
                this.getBooleanValue(CarrierConfigManager.KEY_VONR_SETTING_VISIBILITY_BOOL)

    val isCrossSIMConfigEnabled: Boolean
        get() {
            return if (Build.VERSION.SDK_INT >= VERSION_CODES.TIRAMISU) {
                this.getBooleanValue(CarrierConfigManager.KEY_CARRIER_CROSS_SIM_IMS_AVAILABLE_BOOL) &&
                    this.getBooleanValue(CarrierConfigManager.KEY_ENABLE_CROSS_SIM_CALLING_ON_OPPORTUNISTIC_DATA_BOOL)
            } else {
                false
            }
        }

    val isVoWifiConfigEnabled: Boolean
        get() = this.getBooleanValue(CarrierConfigManager.KEY_CARRIER_WFC_IMS_AVAILABLE_BOOL)

    val isVoWifiWhileRoamingEnabled: Boolean
        get() = this.getBooleanValue(CarrierConfigManager.KEY_CARRIER_DEFAULT_WFC_IMS_ROAMING_ENABLED_BOOL)

    val showIMSinSIMInfo: Boolean
        @RequiresApi(VERSION_CODES.R)
        get() = this.getBooleanValue(CarrierConfigManager.KEY_SHOW_IMS_REGISTRATION_STATUS_BOOL)

    val allowAddingAPNs: Boolean
        get() = this.getBooleanValue(CarrierConfigManager.KEY_ALLOW_ADDING_APNS_BOOL)

    val showVoWifiMode: Boolean
        @RequiresApi(VERSION_CODES.R)
        get() = this.getBooleanValue(CarrierConfigManager.KEY_EDITABLE_WFC_MODE_BOOL)

    val showVoWifiRoamingMode: Boolean
        @RequiresApi(VERSION_CODES.R)
        get() = this.getBooleanValue(CarrierConfigManager.KEY_EDITABLE_WFC_ROAMING_MODE_BOOL)

    val wfcSpnFormatIndex: Int
        get() = this.getIntValue(CarrierConfigManager.KEY_WFC_SPN_FORMAT_IDX_INT)

    val carrierName: String
        get() = this.loadCachedInterface { telephony }.getSubscriptionCarrierName(this.subscriptionId)

    val showVoWifiIcon: Boolean
        get() = this.getBooleanValue(CarrierConfigManager.KEY_SHOW_WIFI_CALLING_ICON_IN_STATUS_BAR_BOOL)

    val alwaysDataRATIcon: Boolean
        @RequiresApi(VERSION_CODES.R)
        get() = this.getBooleanValue(CarrierConfigManager.KEY_ALWAYS_SHOW_DATA_RAT_ICON_BOOL)

    val supportWfcWifiOnly: Boolean
        get() = this.getBooleanValue(CarrierConfigManager.KEY_CARRIER_WFC_SUPPORTS_WIFI_ONLY_BOOL)

    val isVtConfigEnabled: Boolean
        get() = this.getBooleanValue(CarrierConfigManager.KEY_CARRIER_VT_AVAILABLE_BOOL)

    val ssOverUtEnabled: Boolean
        get() =
            if (Build.VERSION.SDK_INT >= VERSION_CODES.Q) {
                this.getBooleanValue(CarrierConfigManager.KEY_CARRIER_SUPPORTS_SS_OVER_UT_BOOL)
            } else {
                false
            }

    val ssOverCDMAEnabled: Boolean
        get() = this.getBooleanValue(CarrierConfigManager.KEY_SUPPORT_SS_OVER_CDMA_BOOL)

    val isShow4GForLteEnabled: Boolean
        @RequiresApi(VERSION_CODES.R)
        get() = this.getBooleanValue(CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL)

    val isHideEnhancedDataIconEnabled: Boolean
        @RequiresApi(VERSION_CODES.R)
        get() = this.getBooleanValue(CarrierConfigManager.KEY_HIDE_LTE_PLUS_DATA_ICON_BOOL)

    val is4GPlusEnabled: Boolean
        get() =
            if (Build.VERSION.SDK_INT >= VERSION_CODES.Q) {
                this.getBooleanValue(CarrierConfigManager.KEY_EDITABLE_ENHANCED_4G_LTE_BOOL) &&
                    this.getBooleanValue(CarrierConfigManager.KEY_ENHANCED_4G_LTE_ON_BY_DEFAULT_BOOL) &&
                    !this.getBooleanValue(CarrierConfigManager.KEY_HIDE_ENHANCED_4G_LTE_BOOL)
            } else {
                this.getBooleanValue(CarrierConfigManager.KEY_EDITABLE_ENHANCED_4G_LTE_BOOL) &&
                    !this.getBooleanValue(CarrierConfigManager.KEY_HIDE_ENHANCED_4G_LTE_BOOL)
            }

    /**
     * Whether 5G SA (standalone) is unlocked for this SIM.
     *
     * Pixel carrier configs frequently ship `[NSA]` only, which keeps the modem off any
     * standalone network no matter what the user picks in Settings. NSA networks, which
     * anchor 5G on LTE (the Russian ones launched in September 2026 among them), only
     * need NSA in the list.
     */
    val isNRConfigEnabled: Boolean
        get() =
            if (Build.VERSION.SDK_INT >= VERSION_CODES.S) {
                this
                    .getIntArrayValue(CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY)
                    .contains(CARRIER_NR_AVAILABILITY_SA)
            } else {
                false
            }

    /** Whether the live config sends USSD over IMS first (USSD_OVER_IMS_PREFERRED). */
    val isUssdOverImsConfigured: Boolean
        @RequiresApi(VERSION_CODES.S)
        get() = this.getIntValue(CarrierConfigManager.KEY_CARRIER_USSD_METHOD_INT) == CarrierConfigManager.USSD_OVER_IMS_PREFERRED

    /** Whether the live config allows SMS over IMS. */
    val isSmsOverImsConfigured: Boolean
        @RequiresApi(VERSION_CODES.S)
        get() = this.getBooleanValue(CarrierConfigManager.ImsSms.KEY_SMS_OVER_IMS_SUPPORTED_BOOL)

    val userAgentConfig: String
        get() = this.getStringValue(KEY_IMS_USER_AGENT) ?: ""

    // Live values behind the "Advanced VoLTE" switches (item 2), shown while unmanaged.
    val isVoLteProvisionedConfig: Boolean
        get() = this.getBooleanValue(CarrierConfigManager.KEY_CARRIER_VOLTE_PROVISIONED_BOOL)

    val isVoLteProvisioningNotRequiredConfig: Boolean
        get() = !this.getBooleanValue(CarrierConfigManager.KEY_CARRIER_VOLTE_PROVISIONING_REQUIRED_BOOL)

    val isVoLteWhileRoamingConfig: Boolean
        @RequiresApi(VERSION_CODES.TIRAMISU)
        get() = this.getBooleanValue(CarrierConfigManager.ImsVoice.KEY_CARRIER_VOLTE_ROAMING_AVAILABLE_BOOL)

    val isVoWifiOnByDefaultConfig: Boolean
        @RequiresApi(VERSION_CODES.R)
        get() = this.getBooleanValue(CarrierConfigManager.KEY_CARRIER_DEFAULT_WFC_IMS_ENABLED_BOOL)

    /**
     * true / false when the IMS registration state could be read, or null ("unknown") when no
     * hidden `ITelephony` variant worked on this build (signature drift, missing method, ...).
     * Ported from upstream Pixel IMS #498.
     */
    val isIMSRegistered: Boolean?
        get() {
            val telephony = this.loadCachedInterface { telephony }
            return ImsRegistrationCheck.resolve(
                listOf(
                    ImsRegistrationCheck.Step("isImsRegisteredForSubscriber(subId)") {
                        ImsRegistrationCheck.invokeIntToBoolean(telephony, "isImsRegisteredForSubscriber", this.subscriptionId)
                    },
                    // No isImsRegistered(slotIndex) step: it resolves to the same isImsRegistered(int) method,
                    // so it could only run after the subId call failed at runtime, and would then pass a
                    // slot index where a subId is expected and report another SIM's state.
                    ImsRegistrationCheck.Step("isImsRegistered(subId)") {
                        telephony.isImsRegistered(this.subscriptionId)
                    },
                ),
            ) { step, e -> Log.w(TAG, "IMS registration check via $step failed", e) }
        }
}
