package dev.bluehouse.enablevolte

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

private const val WORKER_TAG = "PixelIMS:AutoApplyWorker"

/**
 * Re-applies the saved carrier config once Shizuku is reachable.
 *
 * WorkManager rather than a foreground service started from BOOT_COMPLETED: its queue is
 * persisted, so a run that cannot finish now survives reboots and Doze and is retried with
 * backoff. That matters because Shizuku is not up at boot on a non-rooted device — on the
 * test device it appeared 1h43m after boot, far outside any wait a boot-time service could
 * sit through.
 *
 * The short wait below is only for the case where Shizuku is seconds away. The real trigger
 * for a late start is [PixelImsApplication]: ShizukuProvider starts our process as soon as
 * the daemon comes up, and the sticky listener there enqueues this worker.
 */
class AutoApplyWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val repo = SettingsRepository(applicationContext)

        if (!repo.autoApplyEnabled) {
            BootLog.append(applicationContext, WORKER_TAG, "auto-apply disabled, dropping work")
            AutoApplyNotifier.cancelFailed(applicationContext)
            return Result.success()
        }

        if (!awaitShizuku()) {
            BootLog.append(applicationContext, WORKER_TAG, "Shizuku unavailable, will retry with backoff")
            notifyFailure(repo, applicationContext.getString(R.string.notify_failed_shizuku))
            return Result.retry()
        }

        return try {
            val applied = applySettings(repo)
            repo.markApplied()
            BootLog.append(applicationContext, WORKER_TAG, "done, applied to $applied subscription(s)")
            AutoApplyNotifier.cancelFailed(applicationContext)
            QsTiles.requestRefreshNowAndLater(applicationContext)
            Result.success()
        } catch (e: Throwable) {
            BootLog.appendError(applicationContext, WORKER_TAG, "apply failed, will retry", e)
            val reason = "${e.javaClass.simpleName}: ${e.message ?: ""}".take(MAX_REASON_CHARS)
            notifyFailure(repo, applicationContext.getString(R.string.notify_failed_error, reason))
            Result.retry()
        }
    }

    /** One silent notification per boot, and only once the early retries have also failed. */
    private fun notifyFailure(
        repo: SettingsRepository,
        reason: String,
    ) {
        val bootId = repo.currentBootId
        if (!shouldNotifyFailure(runAttemptCount, bootId, repo.failureNotifiedBootId)) return
        repo.failureNotifiedBootId = bootId
        BootLog.append(applicationContext, WORKER_TAG, "attempt ${runAttemptCount + 1} failed, notifying (once per boot)")
        AutoApplyNotifier.notifyFailed(applicationContext, reason)
    }

    /** True once the Shizuku binder is alive and our permission is granted. */
    private suspend fun awaitShizuku(): Boolean {
        if (isShizukuReady()) return true

        val arrived =
            withTimeoutOrNull(SHIZUKU_WAIT_MS) {
                suspendCancellableCoroutine { cont ->
                    val listener =
                        object : Shizuku.OnBinderReceivedListener {
                            override fun onBinderReceived() {
                                Shizuku.removeBinderReceivedListener(this)
                                if (cont.isActive) cont.resume(true)
                            }
                        }
                    // Sticky: fires immediately if the binder arrived between the check above
                    // and this registration, closing that race.
                    Shizuku.addBinderReceivedListenerSticky(listener)
                    cont.invokeOnCancellation { Shizuku.removeBinderReceivedListener(listener) }
                }
            }

        return arrived == true && isShizukuReady()
    }

    private fun isShizukuReady(): Boolean =
        try {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: Throwable) {
            false
        }

    /**
     * Applies saved settings to every active subscription, skipping ones already correct.
     * Throws if any write failed, so the run is retried and not marked as applied.
     */
    private suspend fun applySettings(repo: SettingsRepository): Int {
        BootLog.append(applicationContext, WORKER_TAG, "IMS stack: ${ImsStackDetector.get(applicationContext)}")
        val subscriptions =
            CarrierModer(applicationContext).activeSubscriptions { subId ->
                BootLog.append(applicationContext, WORKER_TAG, "subId $subId: satellite-only (NTN), skipping")
            }
        if (subscriptions.isEmpty()) {
            BootLog.append(applicationContext, WORKER_TAG, "no active subscriptions")
            return 0
        }

        var applied = 0
        var notAccepted = 0
        val failures = mutableListOf<String>()
        for (sim in resolveSims(applicationContext, repo, subscriptions)) {
            val moder = SubscriptionModer(applicationContext, sim.subscriptionId)
            val slotIndex = sim.slot
            if (sim.decision is BindingDecision.UnknownSim) clearLeftovers(sim, moder, repo)?.let { failures += it }
            val settings = settingsFor(sim, repo) ?: continue

            ensurePersistentVoLTE(moder, settings, repo, slotIndex)?.let { failures += it }

            if (moder.matchesSettings(settings)) {
                BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: already matches, no IMS reset needed")
                continue
            }
            if (moder.onlyBackupCallingFlagDiffers(settings) &&
                BackupCalling.read(applicationContext, moder).status(crossSimConfig = true) == BackupCallingStatus.WILL_BE_RESET
            ) {
                BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: backup calling flag was reset by system settings (auto data switch off)")
            }

            // The write stamps repo.lastAppliedAt itself (SubscriptionModer.writeConfigNow),
            // so the broadcasts it causes are ignored as our own echo.
            val result = withContext(Dispatchers.IO) { moder.applyAllSettings(settings).get() }
            if (!result.ok) {
                BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: apply FAILED: ${result.error}")
                failures += "slot $slotIndex: ${result.error}"
                continue
            }
            applyResultLines(slotIndex, result.changed, result.mismatched).forEach {
                BootLog.append(applicationContext, WORKER_TAG, it)
            }
            if (result.resetWaitMs > 0) {
                BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: IMS reset waited ${result.resetWaitMs} ms after an earlier reset (reset rate limit)")
            }
            notAccepted += result.mismatched.size
            applied++
            if (settings.voLTEEnabled || settings.voWiFiEnabled) logImsRegistration(moder, slotIndex)
        }
        if (notAccepted > 0) {
            AutoApplyNotifier.notifyNotAccepted(applicationContext, notAccepted)
        } else if (applied > 0) {
            AutoApplyNotifier.cancelNotAccepted(applicationContext)
        }
        if (failures.isNotEmpty()) throw IllegalStateException(failures.joinToString("; "))
        return applied
    }

    /**
     * The saved settings that belong to [sim]'s card, or null to leave it alone. Adopts an
     * unbound bucket (settings from before SIM binding) for the card on the way.
     */
    private fun settingsFor(
        sim: ResolvedSim,
        repo: SettingsRepository,
    ): SubscriptionSettings? {
        val slotIndex = sim.slot
        val id = shortIdentity(sim.identity)
        if (!sim.awaitsChoice) AutoApplyNotifier.cancelNewSim(applicationContext, slotIndex)
        when (val decision = sim.decision) {
            is BindingDecision.Apply -> {
                val settings = repo.loadSlotSettings(decision.fromSlot) ?: return null
                if (decision.adopt && sim.identity != null) {
                    repo.bindSlot(decision.fromSlot, sim.identity)
                    BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: SIM $id adopts the settings saved for this slot")
                } else if (decision.fromSlot != slotIndex) {
                    BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: SIM $id moved, using its settings saved in slot ${decision.fromSlot}")
                }
                return settings
            }
            is BindingDecision.UnknownSim -> {
                if (decision.foreignSettings) {
                    BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: new SIM ($id), not configured, skipping")
                    AutoApplyNotifier.notifyNewSim(applicationContext, slotIndex, sim.subscriptionId)
                } else {
                    BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: nothing saved, skipping")
                }
                return null
            }
            BindingDecision.NoIdentity -> {
                BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: NoIdentity, SIM unreadable, using the settings saved for this slot")
                return repo.loadSlotSettings(slotIndex).also {
                    if (it == null) BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: nothing saved, skipping")
                }
            }
        }
    }

    /**
     * A card the app has no settings for sits in a slot that still holds what the app wrote
     * for another card in this boot (a SIM or eSIM profile swapped without a reboot): clear
     * those overrides, so the card runs on its carrier's config, and restart IMS.
     * Returns a failure description, or null.
     */
    private suspend fun clearLeftovers(
        sim: ResolvedSim,
        moder: SubscriptionModer,
        repo: SettingsRepository,
    ): String? {
        val slotIndex = sim.slot
        val lastWrite = repo.lastSlotWrite(slotIndex) ?: return null
        val otherTool = withContext(Dispatchers.IO) { ConflictDetector.hasForeignOverrides(moder) }
        if (otherTool == null) {
            BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: could not read the config to look for another tool's overrides, not clearing")
            return null
        }
        if (!shouldClearLeftovers(lastWrite, sim.identity, repo.currentBootId, otherTool)) {
            if (otherTool && sim.identity != null && lastWrite.identity != sim.identity) {
                BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: overrides of SIM ${shortIdentity(lastWrite.identity)} left on SIM ${shortIdentity(sim.identity)}, but another tool's overrides are there too: not clearing")
            }
            return null
        }
        BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: SIM ${shortIdentity(sim.identity)} found the overrides written for SIM ${shortIdentity(lastWrite.identity)}, clearing them")
        val result = withContext(Dispatchers.IO) { moder.clearCarrierConfig().get() }
        if (!result.ok) {
            BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: clearing FAILED: ${result.error}")
            return "slot $slotIndex clear: ${result.error}"
        }
        withContext(Dispatchers.IO) { moder.restartIMSRegistration().get() }
        BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: overrides cleared, IMS restarted")
        return null
    }

    /**
     * Re-sets the VoIMS opt-in if the user wants persistent VoLTE and it is off (a new SIM,
     * or another tool cleared it). Only ever turns it on: switching it off is an explicit
     * user action, never something a background re-apply should do.
     * Returns a failure description, or null.
     */
    private suspend fun ensurePersistentVoLTE(
        moder: SubscriptionModer,
        settings: SubscriptionSettings,
        repo: SettingsRepository,
        slotIndex: Int,
    ): String? {
        if (!settings.persistentVoLTE || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val alreadyOn =
            try {
                moder.isVoImsOptInEnabled
            } catch (e: Throwable) {
                false
            }
        if (alreadyOn) return null
        val result = withContext(Dispatchers.IO) { moder.setPersistentVoLTE(true, repo).get() }
        BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: persistent VoLTE re-enabled, ok=${result.ok} ${result.error ?: ""}")
        return if (result.ok) null else "slot $slotIndex persistent VoLTE: ${result.error}"
    }

    /**
     * Diagnostic only: records whether IMS came back after the reset. resetIms is
     * asynchronous — right after it returns IMS still reads as registered on the old
     * config — so first wait for the drop, then for the re-registration. A config that is
     * in place but not registering points at the network, not at us, so this never fails
     * the run.
     */
    private suspend fun logImsRegistration(
        moder: SubscriptionModer,
        slotIndex: Int,
    ) {
        fun registered() =
            try {
                moder.isIMSRegistered == true
            } catch (e: Throwable) {
                false
            }

        val start = System.currentTimeMillis()
        val dropped =
            withTimeoutOrNull(IMS_DROP_WAIT_MS) {
                while (registered()) delay(IMS_POLL_MS)
                true
            } == true
        if (!dropped) {
            BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: IMS stayed registered, no drop seen within ${IMS_DROP_WAIT_MS / 1000}s")
            return
        }
        val back =
            withTimeoutOrNull(IMS_WAIT_MS) {
                while (!registered()) delay(IMS_POLL_MS)
                true
            } == true
        val seconds = (System.currentTimeMillis() - start) / 1000
        if (back) {
            BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: IMS re-registered ${seconds}s after reset")
        } else {
            BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: IMS not registered ${seconds}s after reset (config is applied)")
        }
    }

    companion object {
        private const val WORK_NAME = "pixel-ims-auto-apply"
        private const val SHIZUKU_WAIT_MS = 60_000L
        private const val IMS_DROP_WAIT_MS = 10_000L
        private const val IMS_WAIT_MS = 30_000L
        private const val IMS_POLL_MS = 1_000L
        private const val MAX_REASON_CHARS = 200

        /**
         * Queues a re-apply. KEEP rather than REPLACE: repeated triggers (boot, package
         * replace, a burst of carrier-config broadcasts) must not cancel a run that is
         * already waiting on Shizuku and restart its backoff from zero.
         */
        fun enqueue(context: Context) {
            val request =
                OneTimeWorkRequestBuilder<AutoApplyWorker>()
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build()

            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
