package dev.bluehouse.enablevolte

/**
 * Least time between two IMS resets of one slot.
 *
 * Two resets less than about a second apart leave AOSP ImsStack (Pixel 11) without its SMS
 * transport until the next reboot ("ImsSmsImpl.sendSms failed: mSmsTL is null"); see
 * [ImsRestartCoalescer]. 2.2 s keeps a margin over that, the same value pixel-ims-apn-tuner
 * 1.0.10 uses.
 */
const val MIN_IMS_RESET_INTERVAL_MS = 2_200L

/**
 * Least time between our last carrier config write for a subscription and an IMS reset of
 * its slot, so the system has sent CARRIER_CONFIG_CHANGED before IMS re-registers.
 */
const val CONFIG_SETTLE_MS = 300L

/**
 * What the gate knows about one slot, in [android.os.SystemClock.elapsedRealtime] millis.
 * Null means "never in this boot".
 */
data class ImsResetState(
    val lastResetElapsed: Long?,
    val lastConfigWriteElapsed: Long?,
)

/**
 * How long to wait before resetting IMS at [now]: the larger of what is left of
 * [MIN_IMS_RESET_INTERVAL_MS] since the last reset and of [CONFIG_SETTLE_MS] since the last
 * config write. Never negative.
 *
 * A time later than [now] cannot come from this boot, since elapsedRealtime only moves
 * forward; it is ignored rather than trusted. The result is also capped at
 * [MIN_IMS_RESET_INTERVAL_MS], so no clock fault can hold a reset back for longer.
 */
fun resetWaitMs(
    now: Long,
    state: ImsResetState,
): Long {
    fun remaining(
        last: Long?,
        span: Long,
    ): Long = if (last == null || last > now) 0 else last + span - now

    val wait =
        maxOf(
            remaining(state.lastResetElapsed, MIN_IMS_RESET_INTERVAL_MS),
            remaining(state.lastConfigWriteElapsed, CONFIG_SETTLE_MS),
        )
    return wait.coerceIn(0, MIN_IMS_RESET_INTERVAL_MS)
}
