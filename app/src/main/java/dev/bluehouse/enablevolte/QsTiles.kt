package dev.bluehouse.enablevolte

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.TileService
import android.util.Log
import androidx.annotation.DrawableRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private const val TILES_TAG = "QsTiles"

/**
 * State the tiles share across service instances. SystemUI binds and unbinds a tile service
 * as the shade opens and closes, so a write or an IMS restart started by a tap outlives the
 * service that started it; it runs in [scope] and records its progress here.
 */
object QsTiles {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** VoLTE tile: slot → value being written. */
    val applying = ConcurrentHashMap<Int, Boolean>()

    /** IMS tile: slots with a restart in progress. */
    val restarting = ConcurrentHashMap.newKeySet<Int>()

    private val components =
        listOf(
            SIM1VoLTEConfigToggleQSTileService::class.java,
            SIM2VoLTEConfigToggleQSTileService::class.java,
            SIM1IMSStatusQSTileService::class.java,
            SIM2IMSStatusQSTileService::class.java,
        )

    /**
     * Asks SystemUI to let every tile of the app read its state again. The tiles are declared
     * active (ACTIVE_TILE in the manifest): SystemUI does not start them when the shade opens,
     * only on a tap or on this request. Without the declaration it ignores the request, and on
     * Android 17 it did not start them on opening the shade either, so they kept old states.
     */
    fun requestRefresh(context: Context) {
        for (cls in components) requestRefresh(context, cls)
    }

    /**
     * [requestRefresh] now and once more after [IMS_SETTLE_MS], for changes after which IMS
     * registers again (a carrier config change, auto-apply). Best effort: the process may be
     * gone before the second one.
     */
    fun requestRefreshNowAndLater(context: Context) {
        val app = context.applicationContext
        requestRefresh(app)
        scope.launch {
            delay(IMS_SETTLE_MS)
            requestRefresh(app)
        }
    }

    /** How long IMS usually takes to register again after a config change or a reset. */
    private const val IMS_SETTLE_MS = 30_000L

    fun requestRefresh(
        context: Context,
        cls: Class<out TileService>,
    ) {
        try {
            TileService.requestListeningState(context, ComponentName(context, cls))
        } catch (e: Exception) {
            // Tile not added, or SystemUI refused: it reads its state the next time it is bound.
            Log.d(TILES_TAG, "requestListeningState ${cls.simpleName}: ${e.message}")
        }
    }
}

/**
 * Base of the per-SIM tiles: resolves the SIM's [SubscriptionModer], reads off the main
 * thread and draws a [QsTileStatus] with one icon each for on, off and unknown.
 */
abstract class SimTileService(
    protected val simSlotIndex: Int,
    @DrawableRes private val iconOn: Int,
    @DrawableRes private val iconOff: Int,
    @DrawableRes private val iconUnknown: Int,
) : TileService() {
    protected val tag: String get() = "${javaClass.simpleName}"

    /** Jobs that belong to one listening period; cancelled when the shade closes. */
    protected var listening: CoroutineScope? = null

    /** What the tile shows now; read by [onClick] to decide whether a tap does anything. */
    @Volatile
    protected var shown: QsTileStatus = QsTileStatus.Unknown

    init {
        // Normally already done by PixelImsApplication; a no-op then.
        HiddenApiAccess.ensure()
    }

    /** Binder calls through Shizuku: call off the main thread. Null when the slot cannot be read. */
    protected fun resolveModer(): SubscriptionModer? =
        try {
            val carrierModer = CarrierModer(applicationContext)
            if (checkShizukuPermission(0) == ShizukuStatus.GRANTED && carrierModer.deviceSupportsIMS) {
                carrierModer
                    .getActiveSubscriptionInfoForSimSlotIndex(simSlotIndex)
                    ?.let { SubscriptionModer(applicationContext, it.subscriptionId) }
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(tag, "cannot reach the SIM in slot $simSlotIndex", e)
            null
        }

    override fun onTileAdded() {
        super.onTileAdded()
        // An active tile draws nothing until asked to.
        QsTiles.requestRefresh(applicationContext, javaClass)
    }

    /** Reads the tile's status from the system. Runs on [Dispatchers.IO]. */
    protected abstract fun readStatus(): QsTileStatus

    override fun onStartListening() {
        super.onStartListening()
        Log.i(tag, "onStartListening")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        listening = scope
        scope.launch { whileListening() }
    }

    override fun onStopListening() {
        listening?.cancel()
        listening = null
        super.onStopListening()
    }

    override fun onDestroy() {
        listening?.cancel()
        listening = null
        super.onDestroy()
    }

    /** Runs on the main thread from [onStartListening] until [onStopListening]. */
    protected open suspend fun whileListening() {
        render(withContext(Dispatchers.IO) { readStatus() })
    }

    protected fun refreshNow(): Job? = listening?.launch { render(withContext(Dispatchers.IO) { readStatus() }) }

    /** Draws [status]. Main thread only. */
    protected fun render(status: QsTileStatus) {
        shown = status
        val tile = qsTile ?: return
        val view = tileView(status)
        tile.state = view.state
        tile.icon =
            Icon.createWithResource(
                this,
                when (view.icon) {
                    QsTileIcon.ON -> iconOn
                    QsTileIcon.OFF -> iconOff
                    QsTileIcon.UNKNOWN -> iconUnknown
                },
            )
        val text = getString(textRes(view.text))
        // Tile.subtitle is API 29+ and the app's minSdk is 28.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = text
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = text
        }
        tile.updateTile()
    }

    /** The subtitle for [QsTileText.ON] and [QsTileText.OFF]. */
    protected abstract fun onOffText(on: Boolean): Int

    private fun textRes(text: QsTileText): Int =
        when (text) {
            QsTileText.ON -> onOffText(true)
            QsTileText.OFF -> onOffText(false)
            QsTileText.UNKNOWN -> R.string.unknown
            QsTileText.APPLYING -> R.string.qs_tile_applying
            QsTileText.FAILED -> R.string.qs_tile_failed
            QsTileText.OPEN_APP -> R.string.qs_tile_open_app
            QsTileText.RESTARTING -> R.string.qs_tile_restarting
        }

    override fun onClick() {
        super.onClick()
        if (!acceptsTap(shown)) return
        if (isLocked) {
            unlockAndRun { onTap() }
        } else {
            onTap()
        }
    }

    /** A tap the current status accepts. Main thread. */
    protected abstract fun onTap()
}
