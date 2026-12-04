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

/**
 * How far two [SettingsRepository.currentBootId] reads within one boot can differ: the id is
 * wall clock minus uptime rounded to seconds, so it can step by one at a second boundary or
 * after an NTP adjustment. Two different boots are minutes apart at the very least.
 */
const val BOOT_ID_TOLERANCE_S = 2L

/**
 * The last reset time saved by an earlier process, if it was saved during this boot.
 * Anything from another boot is meaningless here: elapsedRealtime restarts from zero.
 */
fun storedResetForThisBoot(
    storedElapsed: Long?,
    storedBootId: Long?,
    currentBootId: Long,
): Long? {
    if (storedElapsed == null || storedBootId == null) return null
    return if (kotlin.math.abs(storedBootId - currentBootId) <= BOOT_ID_TOLERANCE_S) storedElapsed else null
}

/**
 * When IMS was last reset per slot and carrier config last written per subscription, in
 * this process. The reset time is also saved in [SettingsRepository] by the caller, because
 * [CarrierConfigReceiver] or [AutoApplyWorker] can start a fresh process right after a reset
 * in the old one; [state] merges that saved value in.
 */
object ImsResetTracker {
    private val lock = Any()
    private val lastResetBySlot = HashMap<Int, Long>()
    private val lastWriteBySub = HashMap<Int, Long>()

    fun noteConfigWrite(
        subId: Int,
        elapsed: Long,
    ) {
        synchronized(lock) { lastWriteBySub[subId] = elapsed }
    }

    fun noteReset(
        slot: Int,
        elapsed: Long,
    ) {
        synchronized(lock) { lastResetBySlot[slot] = elapsed }
    }

    /** [storedReset] is the saved time already checked with [storedResetForThisBoot]. */
    fun state(
        slot: Int,
        subId: Int,
        storedReset: Long?,
    ): ImsResetState =
        synchronized(lock) {
            val inMemory = lastResetBySlot[slot]
            ImsResetState(
                lastResetElapsed = listOfNotNull(inMemory, storedReset).maxOrNull(),
                lastConfigWriteElapsed = lastWriteBySub[subId],
            )
        }
}
