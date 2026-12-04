package dev.bluehouse.enablevolte

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** HomeActivity extra: open the SIM screen of this subscription id. */
const val EXTRA_OPEN_SUB_ID = "dev.bluehouse.enablevolte.OPEN_SUB_ID"

/**
 * Worker attempt (0-based, WorkManager's runAttemptCount) from which a failed auto-apply is
 * worth a notification. Without root, Shizuku usually starts minutes or hours after boot, so
 * the first runs failing is normal; the third comes about five minutes after boot.
 */
const val FAILURE_NOTIFY_MIN_ATTEMPT = 2

/**
 * Whether a failed auto-apply run should notify: not during the first attempts, and at most
 * once per boot ([notifiedBootId] is the boot we last notified in).
 */
fun shouldNotifyFailure(
    runAttempt: Int,
    bootId: Long,
    notifiedBootId: Long,
): Boolean = runAttempt >= FAILURE_NOTIFY_MIN_ATTEMPT && bootId != notifiedBootId

/**
 * Notifications from auto-apply. A successful run never notifies. Each kind has its own id,
 * so a repeat replaces the earlier one. Silent (IMPORTANCE_LOW) and purely informational:
 * nothing here writes to telephony. Without the notification permission all of it is a no-op.
 */
object AutoApplyNotifier {
    private const val CHANNEL_ID = "auto_apply"
    private const val TAG = "PixelIMS:Notifier"
    private const val ID_NEW_SIM_BASE = 100
    private const val ID_NOT_ACCEPTED = 200
    private const val ID_FAILED = 300

    /** Android 13+ needs the runtime permission; older versions only the app-level switch. */
    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** A SIM in [slot] is not configured while the slot holds another card's settings. */
    fun notifyNewSim(
        context: Context,
        slot: Int,
        subscriptionId: Int,
    ) = post(
        context,
        ID_NEW_SIM_BASE + slot,
        context.getString(R.string.notify_new_sim_title, slot + 1),
        context.getString(R.string.notify_new_sim_text),
        openIntent(context, ID_NEW_SIM_BASE + slot, subscriptionId),
    )

    fun cancelNewSim(
        context: Context,
        slot: Int,
    ) = cancel(context, ID_NEW_SIM_BASE + slot)

    /** [count] keys did not read back as written; details are in the log on the home screen. */
    fun notifyNotAccepted(
        context: Context,
        count: Int,
    ) = post(
        context,
        ID_NOT_ACCEPTED,
        context.getString(R.string.notify_not_accepted_title),
        context.getString(R.string.settings_not_accepted, count),
        openIntent(context, ID_NOT_ACCEPTED, null),
    )

    fun cancelNotAccepted(context: Context) = cancel(context, ID_NOT_ACCEPTED)

    fun notifyFailed(
        context: Context,
        reason: String,
    ) = post(
        context,
        ID_FAILED,
        context.getString(R.string.notify_failed_title),
        reason,
        openIntent(context, ID_FAILED, null),
    )

    fun cancelFailed(context: Context) = cancel(context, ID_FAILED)

    private fun openIntent(
        context: Context,
        requestCode: Int,
        subscriptionId: Int?,
    ): PendingIntent {
        val intent =
            Intent(context, HomeActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                subscriptionId?.let { putExtra(EXTRA_OPEN_SUB_ID, it) }
            }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel =
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notify_channel_name), NotificationManager.IMPORTANCE_LOW)
        manager.createNotificationChannel(channel)
    }

    private fun post(
        context: Context,
        id: Int,
        title: String,
        text: String,
        tap: PendingIntent,
    ) {
        if (!hasPermission(context)) return
        try {
            ensureChannel(context)
            val notification =
                NotificationCompat
                    .Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_pixel_ims_x_monochrome)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(tap)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .build()
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // Permission revoked between the check and the call.
            Log.w(TAG, "could not post notification $id", e)
        }
    }

    private fun cancel(
        context: Context,
        id: Int,
    ) {
        NotificationManagerCompat.from(context).cancel(id)
    }
}
