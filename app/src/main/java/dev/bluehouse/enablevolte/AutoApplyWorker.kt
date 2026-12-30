package dev.bluehouse.enablevolte

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import androidx.work.workDataOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 *
 * Nothing is written and IMS is not reset while the phone is in a call, since the reset would
 * drop it: the run ends and a check is queued for a minute later ([enqueueAfterCall]), again
 * and again until the call is over.
 */
class AutoApplyWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    /** This run was queued by an earlier one that found the phone in a call. */
    private val afterCall: Boolean = inputData.getBoolean(KEY_AFTER_CALL, false)

    /** Something was left undone because of a call. */
    private var deferred = false
    private var unknownCallStateLogged = false

    // One run at a time: the normal and the after-call work have different unique names, so
    // WorkManager would happily run both at once, and each would write and reset IMS.
    override suspend fun doWork(): Result = runLock.withLock { run() }

    private suspend fun run(): Result {
        val repo = SettingsRepository(applicationContext)

        if (!repo.autoApplyEnabled) {
            BootLog.append(applicationContext, WORKER_TAG, "auto-apply disabled, dropping work")
            AutoApplyNotifier.cancelFailed(applicationContext)
            return Result.success()
        }

        if (!awaitShizuku()) {
            BootLog.append(applicationContext, WORKER_TAG, "Shizuku unavailable, will retry with backoff")
            notifyFailure(repo, applicationContext.getString(R.string.notify_failed_shizuku))
            return retryLater()
        }

        if (inCall()) {
            waitForCallEnd(repo)
            return Result.success()
        }
        repo.callWait = null

        return try {
            runPendingRestarts(repo)
            val applied = coroutineScope { applySettings(repo, this) }
            if (deferred) {
                // Not markApplied(): the next trigger must look again even if the queued
                // check gets lost.
                waitForCallEnd(repo)
                return Result.success()
            }
            repo.markApplied()
            BootLog.append(applicationContext, WORKER_TAG, "done, applied to $applied subscription(s)")
            AutoApplyNotifier.cancelFailed(applicationContext)
            QsTiles.requestRefreshNowAndLater(applicationContext)
            Result.success()
        } catch (e: Throwable) {
            BootLog.appendError(applicationContext, WORKER_TAG, "apply failed, will retry", e)
            val reason = "${e.javaClass.simpleName}: ${e.message ?: ""}".take(MAX_REASON_CHARS)
            notifyFailure(repo, applicationContext.getString(R.string.notify_failed_error, reason))
            retryLater()
        }
    }

    /**
     * The after-call work never retries by itself: waiting out a backoff of up to hours, it
     * would keep a later call's check from being queued. The normal work takes over.
     */
    private fun retryLater(): Result {
        if (!afterCall) return Result.retry()
        enqueue(applicationContext)
        return Result.success()
    }

    /** Asks for the call state right now; see [inCallDecision]. */
    private fun inCall(): Boolean {
        val check = CallStateReader(applicationContext).read()
        if (check == CallCheck.UNKNOWN && !unknownCallStateLogged) {
            unknownCallStateLogged = true
            BootLog.append(applicationContext, WORKER_TAG, "call state unreadable, going on as if there is no call")
        }
        return inCallDecision(check) == InCallDecision.DEFER
    }

    /** For the moment right before an IMS reset of [slot]; a no leaves a mark for a later run. */
    private fun mayReset(
        slot: Int,
        repo: SettingsRepository,
    ): Boolean {
        if (!inCall()) return true
        deferred = true
        repo.markPendingImsRestart(slot)
        return false
    }

    /** Queues the next check, and logs once per wait, not once per check. */
    private suspend fun waitForCallEnd(repo: SettingsRepository) {
        val (wait, log) = nextCallWait(repo.callWait, SystemClock.elapsedRealtime(), repo.currentBootId)
        repo.callWait = wait
        when (log) {
            CallWaitLog.STARTED -> BootLog.append(applicationContext, WORKER_TAG, "the phone is in a call, waiting for it to end")
            CallWaitLog.LONG -> BootLog.append(applicationContext, WORKER_TAG, "still waiting for a call to end after 2 hours")
            CallWaitLog.NONE -> Unit
        }
        enqueueAfterCall(applicationContext)
    }

    /** IMS resets an earlier run owes because a call was on; the config is already in place. */
    private suspend fun runPendingRestarts(repo: SettingsRepository) {
        val marks = repo.pendingImsRestarts()
        if (marks.isEmpty()) return
        val due = pendingRestartSlots(marks, repo.currentBootId)
        (marks.keys - due.toSet()).forEach { repo.clearPendingImsRestart(it) }
        if (due.isEmpty()) return
        val subscriptions = CarrierModer(applicationContext).subscriptions
        for (slot in due) {
            val sub = subscriptions.firstOrNull { it.simSlotIndex == slot }
            if (sub == null) {
                repo.clearPendingImsRestart(slot)
                continue
            }
            val moder = SubscriptionModer(applicationContext, sub.subscriptionId)
            // The config already matches, so nothing later would reset IMS instead: try again
            // here. Not forever, and not by failing the run: a reset that keeps failing has
            // never been reported as a failed auto-apply.
            var reset = false
            for (attempt in 1..PENDING_RESTART_ATTEMPTS) {
                reset = withContext(Dispatchers.IO) { moder.restartIMSIf { mayReset(slot, repo) }.get() }
                if (deferred) return
                if (reset) break
                if (attempt < PENDING_RESTART_ATTEMPTS) delay(PENDING_RESTART_RETRY_MS)
            }
            repo.clearPendingImsRestart(slot)
            BootLog.append(applicationContext, WORKER_TAG, "slot $slot: IMS ${if (reset) "restarted" else "restart FAILED"} after the call")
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
     *
     * The registration checks run in [watchScope], next to the writes: they only feed the boot
     * log and take up to 40 s each, and a SIM must not wait that long for the one before it.
     */
    private suspend fun applySettings(
        repo: SettingsRepository,
        watchScope: CoroutineScope,
    ): Int {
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
        val watches = mutableListOf<Job>()
        for (sim in resolveSims(applicationContext, repo, subscriptions)) {
            val moder = SubscriptionModer(applicationContext, sim.subscriptionId)
            val slotIndex = sim.slot
            // Again for every SIM: a call may have started while the one before was written.
            if (deferred || inCall()) {
                deferred = true
                break
            }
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
            val result = withContext(Dispatchers.IO) { moder.applyAllSettings(settings) { mayReset(slotIndex, repo) }.get() }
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
            if (result.resetDeferred) {
                BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: applied, the IMS restart waits for the call to end")
            } else if (settings.voLTEEnabled || settings.voWiFiEnabled) {
                watches += watchScope.launch(Dispatchers.IO) { logImsRegistration(moder, slotIndex) }
            }
        }
        if (notAccepted > 0) {
            AutoApplyNotifier.notifyNotAccepted(applicationContext, notAccepted)
        } else if (applied > 0) {
            AutoApplyNotifier.cancelNotAccepted(applicationContext)
        }
        watches.joinAll()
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
        withContext(Dispatchers.IO) { moder.restartIMSIf { mayReset(slotIndex, repo) }.get() }
        val restart = if (deferred) "the IMS restart waits for the call to end" else "IMS restarted"
        BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: overrides cleared, $restart")
        return null
    }

    /**
     * Re-sets the VoIMS opt-in if the user wants persistent VoLTE and it is off (a new SIM,
     * or another tool cleared it). Only ever turns it on: switching it off is an explicit
     * user action, never something a background re-apply should do. On an IMS stack that
     * ignores the opt-in it is neither set nor cleared.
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
        if (result.unsupported) {
            BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: persistent VoLTE has no effect on this IMS stack, not set")
            return null
        }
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
            BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: IMS re-registered over ${imsTechName(moder.imsRegistrationTech) ?: "?"} ${seconds}s after reset")
        } else {
            BootLog.append(applicationContext, WORKER_TAG, "slot $slotIndex: IMS not registered ${seconds}s after reset (config is applied)")
        }
    }

    companion object {
        private const val WORK_NAME = "pixel-ims-auto-apply"
        private const val AFTER_CALL_WORK_NAME = "auto-apply-after-call"
        private const val KEY_AFTER_CALL = "after_call"
        private const val AFTER_CALL_DELAY_S = 60L
        private const val PENDING_RESTART_ATTEMPTS = 3
        private const val PENDING_RESTART_RETRY_MS = 5_000L
        private val runLock = Mutex()
        private val readyLock = Mutex()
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
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, newRequest())
        }

        /**
         * Queues a re-apply once Shizuku is running and allowed, if this boot still needs one.
         * Unlike [enqueue] it replaces a run waiting out its backoff: that wait doubles with
         * every failure, up to 5 hours, so a Shizuku started late would otherwise leave the
         * phone without VoLTE for as long again.
         */
        fun enqueueWhenReady(context: Context) {
            val app = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val repo = SettingsRepository(app)
                    if (!repo.autoApplyEnabled || !repo.needsApply()) return@launch
                    if (!isShizukuPermissionGranted()) {
                        enqueue(app)
                        return@launch
                    }
                    // One at a time: the binder and the grant can arrive together, and the
                    // second must see the run the first one started instead of replacing it.
                    readyLock.withLock {
                        val workManager = WorkManager.getInstance(app)
                        val states = workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME).first().map { it.state }
                        workManager.enqueueUniqueWork(WORK_NAME, readyPolicy(states), newRequest()).await()
                    }
                } catch (e: Exception) {
                    BootLog.appendError(app, WORKER_TAG, "could not queue auto-apply", e)
                }
            }
        }

        /** A run in progress waits for Shizuku itself; anything else gives way to a new run. */
        internal fun readyPolicy(states: List<WorkInfo.State>): ExistingWorkPolicy =
            if (WorkInfo.State.RUNNING in states) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE

        private fun newRequest() =
            OneTimeWorkRequestBuilder<AutoApplyWorker>()
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

        /**
         * Queues a look at the call state in [AFTER_CALL_DELAY_S], unless one is queued
         * already. Not plain KEEP: the after-call run queues its own successor, and KEEP
         * would drop that one because the run asking for it is still going. The worker calls
         * it under [runLock]; the SIM screen does not, and at worst queues one check too many.
         */
        internal suspend fun enqueueAfterCall(context: Context) {
            val workManager = WorkManager.getInstance(context)
            val states = workManager.getWorkInfosForUniqueWorkFlow(AFTER_CALL_WORK_NAME).first().map { it.state }
            if (!needsNewCheck(states)) return
            val request =
                OneTimeWorkRequestBuilder<AutoApplyWorker>()
                    .setInitialDelay(AFTER_CALL_DELAY_S, TimeUnit.SECONDS)
                    .setInputData(workDataOf(KEY_AFTER_CALL to true))
                    .build()
            workManager.enqueueUniqueWork(AFTER_CALL_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        /** True unless a check that has not started yet is queued. */
        internal fun needsNewCheck(states: List<WorkInfo.State>): Boolean =
            states.none { it == WorkInfo.State.ENQUEUED || it == WorkInfo.State.BLOCKED }
    }
}
