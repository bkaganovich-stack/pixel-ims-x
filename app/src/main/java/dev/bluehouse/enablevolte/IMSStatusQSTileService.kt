package dev.bluehouse.enablevolte

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

/**
 * Shows whether IMS is registered for one SIM and reads it again every [IMS_TILE_POLL_MS]
 * while the shade is open. A tap restarts IMS: the tile shows "Restarting…" until
 * registration is back or [IMS_TILE_RESTART_WAIT_MS] has passed since the tap.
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
        val moder = resolveModer()
        return QsTiles.imsStatus(simSlotIndex, moder?.let { readRegistered(it) })
    }

    override suspend fun whileListening() {
        // One moder per listening period; resolving it again costs several Binder calls.
        var moder: SubscriptionModer? = null
        while (coroutineContext.isActive) {
            val status =
                withContext(Dispatchers.IO) {
                    val m = moder ?: resolveModer().also { moder = it }
                    val registered = m?.let { readRegistered(it) }
                    if (registered == null) moder = null
                    QsTiles.imsStatus(simSlotIndex, registered)
                }
            render(status)
            delay(IMS_TILE_POLL_MS)
        }
    }

    override fun busy(): Boolean = QsTiles.restartPending(simSlotIndex)

    override fun onTap() {
        if (busy()) return
        QsTiles.restarts[simSlotIndex] = QsTiles.Restart(SystemClock.elapsedRealtime())
        render(QsTileStatus.Restarting)
        // Shade closed: the process is frozen and the polling loop gone; these let the tile
        // read the result anyway, once IMS has had time to come back and once it must have.
        QsTiles.refreshLater(applicationContext, IMS_TILE_MIN_RESTART_MS * 2)
        QsTiles.refreshLater(applicationContext, IMS_TILE_RESTART_WAIT_MS + IMS_TILE_POLL_MS)
        QsTiles.scope.launch {
            try {
                // Queued on the broker thread behind the reset gate; not waited on.
                val moder = resolveModer()
                if (moder != null) moder.restartIMSRegistration() else QsTiles.restarts.remove(simSlotIndex)
            } catch (e: Exception) {
                Log.w(tag, "IMS restart", e)
                QsTiles.restarts.remove(simSlotIndex)
            }
        }
    }
}
