package dev.bluehouse.enablevolte

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.SystemClock
import android.service.quicksettings.TileService
import android.util.Log
import androidx.annotation.DrawableRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private const val TILES_TAG = "QsTiles"

/**
 * State the tiles share across service instances. SystemUI binds and unbinds a tile service
 * as the shade opens and closes, and once it is closed Android freezes the app's process, so
 * nothing here waits on a timer: progress is kept as timestamps and judged when a tile is
 * read, and later refreshes are asked for through [AlarmManager] ([TileRefreshReceiver]).
 */
object QsTiles {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** VoLTE tile: a write of [target] started at [since] (elapsed time). */
    data class Write(
        val target: Boolean,
        val since: Long,
    )

    /** VoLTE tile: slot → write in flight. */
    val applying = ConcurrentHashMap<Int, Write>()

    /** IMS tile: a restart requested at [since] (elapsed time). */
    class Restart(
        val since: Long,
    ) {
        @Volatile
        var sawUnregistered = false
    }

    /** IMS tile: slot → restart in progress. */
    val restarts = ConcurrentHashMap<Int, Restart>()

    /** The write in flight for [slot], unless it is older than [VOLTE_TILE_APPLY_MAX_MS]. */
    fun pendingWrite(slot: Int): Write? {
        val w = applying[slot] ?: return null
        if (stillBusy(w.since, SystemClock.elapsedRealtime(), VOLTE_TILE_APPLY_MAX_MS)) return w
        applying.remove(slot, w)
        return null
    }

    /** Whether an IMS restart for [slot] is still in its [IMS_TILE_RESTART_WAIT_MS]. */
    fun restartPending(slot: Int): Boolean {
        val r = restarts[slot] ?: return false
        if (stillBusy(r.since, SystemClock.elapsedRealtime(), IMS_TILE_RESTART_WAIT_MS)) return true
        restarts.remove(slot, r)
        return false
    }

    /** IMS tile status for [slot] given what was just read; ends a finished restart. */
    fun imsStatus(
        slot: Int,
        registered: Boolean?,
    ): QsTileStatus {
        val restart = restarts[slot]
        if (restart != null && registered == false) restart.sawUnregistered = true
        val status = imsTileStatus(registered, restart?.since, restart?.sawUnregistered == true, SystemClock.elapsedRealtime())
        if (restart != null && status != QsTileStatus.Restarting) restarts.remove(slot, restart)
        return status
    }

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
        requestRefresh(context)
        refreshLater(context, IMS_SETTLE_MS)
    }

    /** How long IMS usually takes to register again after a config change or a reset. */
    const val IMS_SETTLE_MS = 35_000L

    /**
     * Asks for [requestRefresh] in about [delayMs] through [AlarmManager], which works while
     * the app's process is frozen or gone. Inexact and not waking the phone: it fires at the
     * latest when the screen comes on, before the shade can be seen.
     */
    fun refreshLater(
        context: Context,
        delayMs: Long,
    ) {
        val app = context.applicationContext
        val alarms = app.getSystemService(AlarmManager::class.java) ?: return
        val intent =
            PendingIntent.getBroadcast(
                app,
                // One pending alarm per delay; a newer request replaces an older one.
                delayMs.toInt(),
                Intent(app, TileRefreshReceiver::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        try {
            alarms.setWindow(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + delayMs, REFRESH_WINDOW_MS, intent)
        } catch (e: Exception) {
            Log.w(TILES_TAG, "cannot schedule a tile refresh", e)
        }
    }

    private const val REFRESH_WINDOW_MS = 5_000L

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

/** Fired by [QsTiles.refreshLater]: lets the tiles read their state again. */
class TileRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        QsTiles.requestRefresh(context)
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
        // Judged from the shared state and the clock, never from what the tile shows: a
        // stale "Restarting…" or "Applying…" must not swallow taps.
        if (busy()) return
        if (isLocked) {
            unlockAndRun { onTap() }
        } else {
            onTap()
        }
    }

    /** Work a tap started for this slot is still running. */
    protected abstract fun busy(): Boolean

    /** A tap while not [busy]. Main thread. */
    protected abstract fun onTap()
}
