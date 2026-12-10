package dev.bluehouse.enablevolte

import android.service.quicksettings.Tile

/**
 * What a Quick Settings tile (VoLTE or IMS, one per SIM) knows about its feature.
 *
 * Compact tiles show only an icon and its tint, so every status maps to an icon that says
 * on, off or unknown by itself ([tileView]); the text goes to the subtitle and TalkBack.
 */
sealed interface QsTileStatus {
    /** No Shizuku, no SIM in the slot, or the value could not be read. */
    data object Unknown : QsTileStatus

    /** The feature is on or off, as read from the system. */
    data class Settled(
        val on: Boolean,
    ) : QsTileStatus

    /** VoLTE tile: a write to [target] is queued and not yet read back. */
    data class Applying(
        val target: Boolean,
    ) : QsTileStatus

    /** VoLTE tile: the write did not take; [current] is what the system still has. */
    data class Failed(
        val current: Boolean,
    ) : QsTileStatus

    /**
     * VoLTE tile: the slot holds another card's settings and the user has not picked an
     * option in the app yet, so the tile changes nothing.
     */
    data class NeedsApp(
        val current: Boolean,
    ) : QsTileStatus

    /** IMS tile: a restart was requested and registration is not back yet. */
    data object Restarting : QsTileStatus
}

enum class QsTileIcon { ON, OFF, UNKNOWN }

/** The text under the tile name. */
enum class QsTileText { ON, OFF, UNKNOWN, APPLYING, FAILED, OPEN_APP, RESTARTING }

data class QsTileView(
    /** One of [Tile.STATE_ACTIVE], [Tile.STATE_INACTIVE], [Tile.STATE_UNAVAILABLE]. */
    val state: Int,
    val icon: QsTileIcon,
    val text: QsTileText,
)

/**
 * How a tile shows [status]. While a write is in flight the tile already shows where it is
 * going, so a tap has a visible effect at once; a failed write shows what the system kept.
 */
fun tileView(status: QsTileStatus): QsTileView =
    when (status) {
        QsTileStatus.Unknown -> QsTileView(Tile.STATE_UNAVAILABLE, QsTileIcon.UNKNOWN, QsTileText.UNKNOWN)
        is QsTileStatus.Settled -> settled(status.on, if (status.on) QsTileText.ON else QsTileText.OFF)
        is QsTileStatus.Applying -> settled(status.target, QsTileText.APPLYING)
        is QsTileStatus.Failed -> settled(status.current, QsTileText.FAILED)
        is QsTileStatus.NeedsApp -> settled(status.current, QsTileText.OPEN_APP)
        // "?" rather than the "not registered" icon: a restart is not a failure.
        QsTileStatus.Restarting -> QsTileView(Tile.STATE_INACTIVE, QsTileIcon.UNKNOWN, QsTileText.RESTARTING)
    }

private fun settled(
    on: Boolean,
    text: QsTileText,
) = QsTileView(
    if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
    if (on) QsTileIcon.ON else QsTileIcon.OFF,
    text,
)

/**
 * Whether a tap on a tile in [status] may start anything. A tap while the first read is still
 * running ([QsTileStatus.Unknown]) counts: the tap reads the state again itself.
 */
fun acceptsTap(status: QsTileStatus): Boolean =
    when (status) {
        QsTileStatus.Unknown, is QsTileStatus.Settled, is QsTileStatus.Failed, is QsTileStatus.NeedsApp -> true
        is QsTileStatus.Applying, QsTileStatus.Restarting -> false
    }

/** What the VoLTE tile does with the app's saved settings for its card after a write. */
enum class TileSave {
    /** Update the saved VoLTE value, so auto-apply keeps the change after a reboot. */
    SAVE,

    /** Nothing is saved for this card: the app does not manage it, and the tile does not start to. */
    NOTHING_SAVED,

    /** The bucket holds another card's settings awaiting the user's choice: change nothing. */
    BLOCKED,
}

fun tileSave(
    awaitsChoice: Boolean,
    hasSavedSettings: Boolean,
): TileSave =
    when {
        awaitsChoice -> TileSave.BLOCKED
        hasSavedSettings -> TileSave.SAVE
        else -> TileSave.NOTHING_SAVED
    }

/** The VoLTE tile's status once the write finished and the value was read back. */
fun afterWrite(
    target: Boolean,
    writeOk: Boolean,
    readBack: Boolean?,
    before: Boolean,
): QsTileStatus =
    when {
        readBack == null -> if (writeOk) QsTileStatus.Unknown else QsTileStatus.Failed(before)
        writeOk && readBack == target -> QsTileStatus.Settled(readBack)
        else -> QsTileStatus.Failed(readBack)
    }

/** How often the IMS tile reads registration while it is listening or restarting. */
const val IMS_TILE_POLL_MS = 2_000L

/** How long after a reset the IMS tile waits for registration before it shows the result. */
const val IMS_TILE_RESTART_WAIT_MS = 30_000L

/**
 * Right after a reset the old registration can still be reported for a moment. Unless the
 * tile has seen IMS drop, it trusts "registered" only from this long after the reset on.
 */
const val IMS_TILE_MIN_RESTART_MS = 5_000L

/**
 * IMS tile after a restart: null keeps "Restarting" until registration is back or
 * [IMS_TILE_RESTART_WAIT_MS] has passed since the reset; then the status it reads.
 */
fun afterRestartPoll(
    registered: Boolean?,
    msSinceReset: Long,
    sawUnregistered: Boolean,
): QsTileStatus? =
    when {
        registered == true && (sawUnregistered || msSinceReset >= IMS_TILE_MIN_RESTART_MS) -> QsTileStatus.Settled(true)
        msSinceReset >= IMS_TILE_RESTART_WAIT_MS -> registered?.let { QsTileStatus.Settled(it) } ?: QsTileStatus.Unknown
        else -> null
    }

/**
 * IMS tile status from what it reads now. [restartStartedAt] (elapsed time of the tap that
 * restarted IMS, or null) is kept in memory, not waited on: the app's process is frozen once
 * the shade closes, so nothing may depend on a timer in it. However late the tile is read,
 * "Restarting" ends [IMS_TILE_RESTART_WAIT_MS] after the tap.
 */
fun imsTileStatus(
    registered: Boolean?,
    restartStartedAt: Long?,
    sawUnregistered: Boolean,
    now: Long,
): QsTileStatus {
    if (restartStartedAt != null) {
        val done = afterRestartPoll(registered, now - restartStartedAt, sawUnregistered)
        if (done == null) return QsTileStatus.Restarting
        return done
    }
    return registered?.let { QsTileStatus.Settled(it) } ?: QsTileStatus.Unknown
}

/** How long "Applying…" may last before the VoLTE tile trusts what it reads again. */
const val VOLTE_TILE_APPLY_MAX_MS = 30_000L
