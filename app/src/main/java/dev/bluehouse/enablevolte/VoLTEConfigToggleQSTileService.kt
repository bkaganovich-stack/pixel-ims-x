package dev.bluehouse.enablevolte

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.telephony.CarrierConfigManager
import androidx.annotation.DrawableRes
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.lang.IllegalStateException

class SIM1VoLTEConfigToggleQSTileService : VoLTEConfigToggleQSTileService(0, R.drawable.ic_qs_volte_sim1)

class SIM2VoLTEConfigToggleQSTileService : VoLTEConfigToggleQSTileService(1, R.drawable.ic_qs_volte_sim2)

open class VoLTEConfigToggleQSTileService(
    private val simSlotIndex: Int,
    @DrawableRes private val iconRes: Int,
) : TileService() {
    @Suppress("ktlint:standard:property-naming")
    private val TAG = "SIM${simSlotIndex}VoLTEConfigToggleQSTileService"

    init {
        HiddenApiBypass.addHiddenApiExemptions("L")
        HiddenApiBypass.addHiddenApiExemptions("I")
    }

    private val moder: SubscriptionModer? get() {
        val carrierModer = CarrierModer(this.applicationContext)

        try {
            if (checkShizukuPermission(0) == ShizukuStatus.GRANTED && carrierModer.deviceSupportsIMS) {
                carrierModer.subscriptions
                val sub =
                    carrierModer.getActiveSubscriptionInfoForSimSlotIndex(this.simSlotIndex)
                        ?: return null
                return SubscriptionModer(this.applicationContext, sub.subscriptionId)
            }
        } catch (_: IllegalStateException) {
        }
        return null
    }

    private val volteEnabled: Boolean? get() {
        /*
         * true: VoLTE enabled
         * false: VoLTE disabled
         * null: cannot determine status (Shizuku not running or permission not granted, SIM slot not active, ...)
         */
        val moder = this.moder ?: return null
        try {
            return moder.isVoLteConfigEnabled
        } catch (_: IllegalStateException) {
        }
        return null
    }

    override fun onTileAdded() {
        super.onTileAdded()
        if (this.volteEnabled == null) {
            qsTile.state = Tile.STATE_UNAVAILABLE
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        this.render(this.volteEnabled)
    }

    private fun render(volteEnabled: Boolean?) {
        val tile = qsTile ?: return
        tile.icon = Icon.createWithResource(this, iconRes)
        tile.state =
            when (volteEnabled) {
                true -> Tile.STATE_ACTIVE
                false -> Tile.STATE_INACTIVE
                null -> Tile.STATE_UNAVAILABLE
            }
        val status =
            getString(
                when (volteEnabled) {
                    true -> R.string.enabled
                    false -> R.string.disabled
                    null -> R.string.unknown
                },
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = status
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = status
        }
        tile.updateTile()
    }

    private fun toggleVoLTEStatus() {
        val moder = this.moder ?: return
        val volteEnabled = this.volteEnabled ?: return
        moder.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL, !volteEnabled)
        // Not scheduleImsRestart: once the shade closes this process may be gone before a
        // delayed restart fires. The reset is queued now; quick repeated taps are spaced
        // out by the reset gate in SubscriptionModer.resetImsNow.
        moder.restartIMSRegistration()
        this.render(!volteEnabled)
    }

    // Called when the user taps on your tile in an active or inactive state.
    override fun onClick() {
        super.onClick()
        if (isLocked) {
            unlockAndRun { toggleVoLTEStatus() }
        } else {
            toggleVoLTEStatus()
        }
    }
}
