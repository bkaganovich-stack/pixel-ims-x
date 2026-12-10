package dev.bluehouse.enablevolte

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.CarrierConfigManager
import android.util.Log

private const val CARRIER_TAG = "PixelIMS:CarrierConfigReceiver"

/**
 * Queues [AutoApplyWorker] when the phone process reloads the carrier config: a SIM reload
 * or swap, airplane mode, "Reset mobile network settings", or com.android.phone restarting.
 * A phone process restart drops every in-memory override; a SIM swap does not (overrides are
 * kept per slot), which is what [shouldClearLeftovers] is for.
 *
 * This lives apart from [BootReceiver] because it must be exported. CarrierConfigLoader
 * sends ACTION_CARRIER_CONFIG_CHANGED from the phone process (uid 1001), and a non-exported
 * receiver only accepts broadcasts from its own uid or the system uid (1000), so the
 * platform silently skipped us. Exporting is safe: the action is a protected broadcast, so
 * only the system and the phone process can send it, and any other action an app might
 * aim at us explicitly is ignored. Even a spoofed trigger only makes [AutoApplyWorker]
 * compare the live config with the saved one.
 */
class CarrierConfigReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != CarrierConfigManager.ACTION_CARRIER_CONFIG_CHANGED) return

        // Any change, our own writes from the app's screens included: the VoLTE and IMS
        // tiles read their state again, and once more when IMS has had time to register.
        QsTiles.requestRefreshNowAndLater(context)

        val repo = SettingsRepository(context)
        if (!repo.autoApplyEnabled) {
            Log.d(CARRIER_TAG, "Auto-apply disabled, ignoring carrier config change")
            return
        }

        // The platform broadcasts this in response to our own overrideConfig call too, so
        // reacting to it unconditionally would re-apply forever.
        val now = System.currentTimeMillis()
        if (CarrierConfigEcho.isOwnEcho(now, repo.lastAppliedAt)) {
            Log.d(CARRIER_TAG, "Carrier config changed ${now - repo.lastAppliedAt}ms after our own write — echo, ignoring")
            return
        }
        BootLog.append(context, CARRIER_TAG, "carrier config changed externally — queueing auto-apply")
        // Force a re-check: the config we hold may have just been replaced.
        repo.lastAppliedBootId = 0
        AutoApplyWorker.enqueue(context)
    }
}

/** Tells our own overrideConfig echo apart from a genuine carrier config reload. */
object CarrierConfigEcho {
    /**
     * How long after our own write a carrier config broadcast counts as its echo. A genuine
     * reset (airplane mode, SIM reload, an OTA, a phone process restart) arrives well after.
     */
    const val ECHO_WINDOW_MS = 10_000L

    /**
     * True if a broadcast at [now] is the echo of the write recorded at [lastAppliedAt].
     * A [lastAppliedAt] in the future (the clock was set back) is not treated as an echo,
     * so a clock change cannot mute re-applies.
     */
    fun isOwnEcho(
        now: Long,
        lastAppliedAt: Long,
    ): Boolean = now - lastAppliedAt in 0 until ECHO_WINDOW_MS
}
