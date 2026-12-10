package dev.bluehouse.enablevolte

import android.os.SystemClock
import android.telephony.CarrierConfigManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class SIM1VoLTEConfigToggleQSTileService :
    VoLTEConfigToggleQSTileService(
        0,
        R.drawable.ic_qs_volte_sim1,
        R.drawable.ic_qs_volte_sim1_off,
        R.drawable.ic_qs_volte_sim1_unknown,
    )

class SIM2VoLTEConfigToggleQSTileService :
    VoLTEConfigToggleQSTileService(
        1,
        R.drawable.ic_qs_volte_sim2,
        R.drawable.ic_qs_volte_sim2_off,
        R.drawable.ic_qs_volte_sim2_unknown,
    )

/** Upper bound for one write through the broker queue; normally well under a second. */
private const val WRITE_TIMEOUT_S = 20L

/**
 * Turns VoLTE for one SIM on or off. A tap shows the new value with "Applying…" at once,
 * writes it, saves it to the app's settings for this card (so auto-apply keeps it after a
 * reboot), restarts IMS and shows what the system reads back.
 */
open class VoLTEConfigToggleQSTileService(
    simSlotIndex: Int,
    iconOn: Int,
    iconOff: Int,
    iconUnknown: Int,
) : SimTileService(simSlotIndex, iconOn, iconOff, iconUnknown) {
    override fun onOffText(on: Boolean): Int = if (on) R.string.enabled else R.string.disabled

    private fun readVoLte(moder: SubscriptionModer): Boolean? =
        try {
            moder.isVoLteConfigEnabled
        } catch (e: Exception) {
            Log.w(tag, "cannot read VoLTE", e)
            null
        }

    override fun readStatus(): QsTileStatus {
        // A write in flight: the old value may still be read back; show where it is going.
        QsTiles.pendingWrite(simSlotIndex)?.let { return QsTileStatus.Applying(it.target) }
        val moder = resolveModer() ?: return QsTileStatus.Unknown
        return readVoLte(moder)?.let { QsTileStatus.Settled(it) } ?: QsTileStatus.Unknown
    }

    override fun busy(): Boolean = QsTiles.pendingWrite(simSlotIndex) != null

    override fun onTap() {
        if (QsTiles.pendingWrite(simSlotIndex) != null) return
        val app = applicationContext
        QsTiles.scope.launch {
            val moder = resolveModer()
            val before = moder?.let { readVoLte(it) }
            if (moder == null || before == null) {
                show(QsTileStatus.Unknown)
                return@launch
            }
            val repo = SettingsRepository(app)
            val sim =
                try {
                    resolveSim(app, repo, moder.subscriptionId)
                } catch (e: Exception) {
                    Log.w(tag, "cannot resolve the SIM binding", e)
                    null
                }
            // No identity (ICCID unreadable): the settings live in the slot's own bucket.
            val storageSlot = sim?.storageSlot ?: simSlotIndex
            val save = tileSave(sim?.awaitsChoice == true, repo.hasSettings(storageSlot))
            if (save == TileSave.BLOCKED) {
                show(QsTileStatus.NeedsApp(before))
                return@launch
            }
            val target = !before
            val write = QsTiles.Write(target, SystemClock.elapsedRealtime())
            if (QsTiles.applying.putIfAbsent(simSlotIndex, write) != null) return@launch
            try {
                show(QsTileStatus.Applying(target))
                val result =
                    try {
                        moder
                            .updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL, target)
                            .get(WRITE_TIMEOUT_S, TimeUnit.SECONDS)
                    } catch (e: Exception) {
                        Log.w(tag, "VoLTE write did not finish", e)
                        BrokerResult(false, "${e.javaClass.simpleName}: ${e.message}")
                    }
                if (result.ok) {
                    if (save == TileSave.SAVE) {
                        repo.loadSlotSettings(storageSlot)?.let {
                            repo.saveSlotSettings(storageSlot, it.copy(voLTEEnabled = target), sim?.identity)
                        }
                    }
                    // Not scheduleImsRestart: once the shade closes this process may be gone
                    // before a delayed restart fires. Quick repeated taps are spaced out by
                    // the reset gate in SubscriptionModer.resetImsNow.
                    moder.restartIMSRegistration()
                    QsTiles.refreshLater(applicationContext, QsTiles.IMS_SETTLE_MS)
                }
                Log.i(tag, "VoLTE $before -> $target: ok=${result.ok} saved=$save")
                show(afterWrite(target, result.ok, readVoLte(moder), before))
            } finally {
                QsTiles.applying.remove(simSlotIndex, write)
            }
        }
    }

    /** Draws [status] if the shade is still open; otherwise asks SystemUI to read it later. */
    private suspend fun show(status: QsTileStatus) =
        withContext(Dispatchers.Main) {
            if (listening != null) {
                render(status)
            } else if (status !is QsTileStatus.Applying) {
                QsTiles.requestRefresh(applicationContext, this@VoLTEConfigToggleQSTileService.javaClass)
            }
        }
}
