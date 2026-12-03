package dev.bluehouse.enablevolte

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.DrawableRes
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.lang.IllegalStateException

class SIM1IMSStatusQSTileService : IMSStatusQSTileService(0, R.drawable.ic_qs_ims_sim1)

class SIM2IMSStatusQSTileService : IMSStatusQSTileService(1, R.drawable.ic_qs_ims_sim2)

open class IMSStatusQSTileService(
    private val simSlotIndex: Int,
    @DrawableRes private val iconRes: Int,
) : TileService() {
    init {
        HiddenApiBypass.addHiddenApiExemptions("L")
        HiddenApiBypass.addHiddenApiExemptions("I")
    }

    private val moder: SubscriptionModer? get() {
        val carrierModer = CarrierModer(this.applicationContext)

        try {
            if (checkShizukuPermission(0) == ShizukuStatus.GRANTED && carrierModer.deviceSupportsIMS) {
                val sub =
                    carrierModer.getActiveSubscriptionInfoForSimSlotIndex(this.simSlotIndex)
                        ?: return null
                return SubscriptionModer(this.applicationContext, sub.subscriptionId)
            }
        } catch (_: IllegalStateException) {
        }
        return null
    }
    private val imsActivated: Boolean? get() {
        /*
         * true: VoLTE enabled
         * false: VoLTE disabled
         * null: cannot determine status (Shizuku not running or permission not granted, SIM slot not active,
         *       no IMS registration check variant available on this build, ...)
         */
        val moder = this.moder ?: return null
        try {
            return moder.isIMSRegistered
        } catch (_: IllegalStateException) {
        }
        return null
    }

    override fun onTileAdded() {
        super.onTileAdded()
        if (this.imsActivated == null) {
            qsTile.state = Tile.STATE_UNAVAILABLE
        }
    }

    private fun refreshStatus() {
        val tile = qsTile ?: return
        val imsActivated = this.imsActivated
        tile.icon = Icon.createWithResource(this, iconRes)
        tile.state =
            when (imsActivated) {
                true -> Tile.STATE_ACTIVE
                false -> Tile.STATE_INACTIVE
                null -> Tile.STATE_UNAVAILABLE
            }
        val status =
            getString(
                when (imsActivated) {
                    true -> R.string.registered
                    false -> R.string.unregistered
                    null -> R.string.unknown
                },
            )
        // Tile.subtitle is API 29+ and the app's minSdk is 28.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = status
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = status
        }
        tile.updateTile()
    }

    override fun onStartListening() {
        super.onStartListening()
        this.refreshStatus()
    }

    override fun onClick() {
        super.onClick()
        moder?.restartIMSRegistration()
        this.refreshStatus()
    }
}
