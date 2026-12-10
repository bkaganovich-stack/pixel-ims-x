package dev.bluehouse.enablevolte

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class SIM1IMSStatusQSTileService :
    IMSStatusQSTileService(
        0,
        R.drawable.ic_qs_ims_sim1,
        R.drawable.ic_qs_ims_sim1_off,
        R.drawable.ic_qs_ims_sim1_unknown,
    )

class SIM2IMSStatusQSTileService :
    IMSStatusQSTileService(
        1,
        R.drawable.ic_qs_ims_sim2,
        R.drawable.ic_qs_ims_sim2_off,
        R.drawable.ic_qs_ims_sim2_unknown,
    )

/** The reset waits in the broker queue and behind the reset gate; this bounds the wait. */
private const val RESET_TIMEOUT_S = 60L

/**
 * Shows whether IMS is registered for one SIM and reads it again every [IMS_TILE_POLL_MS]
 * while the shade is open. A tap restarts IMS: the tile shows "Restarting…" until
 * registration is back or [IMS_TILE_RESTART_WAIT_MS] has passed.
 */
open class IMSStatusQSTileService(
    simSlotIndex: Int,
    iconOn: Int,
    iconOff: Int,
    iconUnknown: Int,
) : SimTileService(simSlotIndex, iconOn, iconOff, iconUnknown) {
    override fun onOffText(on: Boolean): Int = if (on) R.string.registered else R.string.unregistered

    private fun readRegistered(moder: SubscriptionModer): Boolean? =
        try {
            moder.isIMSRegistered
        } catch (e: Exception) {
            Log.w(tag, "cannot read IMS registration", e)
            null
        }

    override fun readStatus(): QsTileStatus {
        if (simSlotIndex in QsTiles.restarting) return QsTileStatus.Restarting
        val moder = resolveModer() ?: return QsTileStatus.Unknown
        return readRegistered(moder)?.let { QsTileStatus.Settled(it) } ?: QsTileStatus.Unknown
    }

    override suspend fun whileListening() {
        // One moder per listening period; resolving it again costs several Binder calls.
        var moder: SubscriptionModer? = null
        while (coroutineContext.isActive) {
            val status =
                withContext(Dispatchers.IO) {
                    if (simSlotIndex in QsTiles.restarting) return@withContext QsTileStatus.Restarting
                    val m = moder ?: resolveModer().also { moder = it } ?: return@withContext QsTileStatus.Unknown
                    readRegistered(m)?.let { QsTileStatus.Settled(it) } ?: QsTileStatus.Unknown.also { moder = null }
                }
            render(status)
            delay(IMS_TILE_POLL_MS)
        }
    }

    override fun onTap() {
        if (!QsTiles.restarting.add(simSlotIndex)) return
        render(QsTileStatus.Restarting)
        val app = applicationContext
        QsTiles.scope.launch {
            try {
                val moder = resolveModer() ?: return@launch
                moder.restartIMSRegistration().get(RESET_TIMEOUT_S, TimeUnit.SECONDS)
                val resetAt = SystemClock.elapsedRealtime()
                var sawUnregistered = false
                while (true) {
                    val registered = readRegistered(moder)
                    if (registered == false) sawUnregistered = true
                    val done = afterRestartPoll(registered, SystemClock.elapsedRealtime() - resetAt, sawUnregistered)
                    if (done != null) {
                        Log.i(tag, "IMS restart: $done")
                        break
                    }
                    delay(IMS_TILE_POLL_MS)
                }
            } catch (e: Exception) {
                Log.w(tag, "IMS restart", e)
            } finally {
                QsTiles.restarting.remove(simSlotIndex)
            }
            // While the shade is open the polling loop picks the result up; otherwise ask
            // SystemUI to let the tile read it, so the closed tile does not keep "Restarting…".
            withContext(Dispatchers.Main) {
                if (listening == null) QsTiles.requestRefresh(app, this@IMSStatusQSTileService.javaClass)
            }
        }
    }
}
