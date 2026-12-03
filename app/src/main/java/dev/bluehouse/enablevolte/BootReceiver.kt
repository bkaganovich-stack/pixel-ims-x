package dev.bluehouse.enablevolte

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

private const val BOOT_TAG = "PixelIMS:BootReceiver"

/**
 * Queues [AutoApplyWorker] after a reboot or an update of our own APK, both of which
 * discard our carrier config overrides.
 *
 * Overrides are not persistent — Android 17 rejects overrideConfig(persistent = true) from a
 * non-system app — so they are lost on reboot, and the platform also drops them when the
 * build fingerprint or the carrier config package changes. Carrier config reloads without a
 * reboot are handled by [CarrierConfigReceiver], which has to be exported; this receiver
 * only takes broadcasts from the system and stays non-exported.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val repo = SettingsRepository(context)
        if (!repo.autoApplyEnabled) {
            Log.d(BOOT_TAG, "Auto-apply disabled, ignoring ${intent.action}")
            return
        }

        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                BootLog.append(context, BOOT_TAG, "=== ${intent.action} — queueing auto-apply ===")
                AutoApplyWorker.enqueue(context)
            }
        }
    }
}
