package dev.bluehouse.enablevolte

import android.content.Context
import android.telephony.TelephonyManager
import android.util.Log
import com.android.internal.telecom.ITelecomService
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import kotlin.math.abs

private const val CALL_TAG = "PixelIMS:CallState"

/** Whether the phone is in a call (ringing, dialing, active or on hold) on any SIM. */
enum class CallCheck { IDLE, IN_CALL, UNKNOWN }

/** What [AutoApplyWorker] does with the config write or the IMS reset it is about to make. */
enum class InCallDecision { PROCEED, DEFER }

/**
 * An IMS reset drops a VoLTE or VoWiFi call, so auto-apply waits for the call to end.
 * [CallCheck.UNKNOWN] proceeds: a phone whose call state cannot be read behaves as it did
 * before this check existed, rather than never getting its settings back.
 */
fun inCallDecision(check: CallCheck): InCallDecision =
    when (check) {
        CallCheck.IN_CALL -> InCallDecision.DEFER
        CallCheck.IDLE, CallCheck.UNKNOWN -> InCallDecision.PROCEED
    }

/**
 * The per-subscription fallback: in a call if any SIM is, idle only if every SIM says so.
 * Null is a SIM whose state could not be read.
 */
fun combineCallStates(states: List<Int?>): CallCheck =
    when {
        states.any { it != null && it != TelephonyManager.CALL_STATE_IDLE } -> CallCheck.IN_CALL
        states.isEmpty() || states.any { it == null } -> CallCheck.UNKNOWN
        else -> CallCheck.IDLE
    }

/**
 * For some minutes after an emergency call the phone may be in emergency callback mode, so
 * that the emergency service can call back. The call itself is over by then, but an IMS reset
 * could still get in the way, so it counts as a call. Null: could not be read, no say.
 */
fun withEmergencyCallback(
    check: CallCheck,
    modes: List<Boolean?>,
): CallCheck = if (modes.any { it == true }) CallCheck.IN_CALL else check

/** A wait of auto-apply for a call to end: when it began, in which boot, and what was logged. */
data class CallWait(
    val sinceElapsed: Long,
    val bootId: Long,
    val longWaitLogged: Boolean = false,
)

/** After this long in one wait, one more line goes to the log. There is no upper limit. */
const val LONG_CALL_WAIT_MS = 2 * 60 * 60 * 1000L

enum class CallWaitLog { NONE, STARTED, LONG }

/** The wait to save after finding the phone in a call, and the line to log, if any. */
fun nextCallWait(
    saved: CallWait?,
    now: Long,
    bootId: Long,
): Pair<CallWait, CallWaitLog> {
    if (saved == null || abs(saved.bootId - bootId) > BOOT_ID_TOLERANCE_S || saved.sinceElapsed > now) {
        return CallWait(now, bootId) to CallWaitLog.STARTED
    }
    if (!saved.longWaitLogged && now - saved.sinceElapsed > LONG_CALL_WAIT_MS) {
        return saved.copy(longWaitLogged = true) to CallWaitLog.LONG
    }
    return saved to CallWaitLog.NONE
}

/**
 * The slots whose IMS reset was put off by a call in this boot. [marks] is slot → the boot
 * the mark was made in; a reboot registers IMS from scratch, so older marks mean nothing.
 */
fun pendingRestartSlots(
    marks: Map<Int, Long>,
    currentBootId: Long,
): List<Int> = marks.filterValues { abs(it - currentBootId) <= BOOT_ID_TOLERANCE_S }.keys.sorted()

/**
 * Reads the call state through Shizuku, as the shell: the app itself holds no
 * READ_PHONE_STATE. Telecom knows about every SIM at once; telephony is the fallback.
 */
class CallStateReader(
    private val context: Context,
) : Moder() {
    private val telecom: ITelecomService
        get() {
            val binder = SystemServiceHelper.getSystemService(Context.TELECOM_SERVICE) ?: throw IllegalStateException("no telecom service")
            return ITelecomService.Stub.asInterface(ShizukuBinderWrapper(binder))
        }

    /** Never throws. Does Binder calls, so not for the main thread. */
    fun read(): CallCheck {
        val check =
            try {
                if (telecom.isInCall(SHELL_PACKAGE, null)) CallCheck.IN_CALL else CallCheck.IDLE
            } catch (e: Throwable) {
                Log.w(CALL_TAG, "ITelecomService.isInCall failed, asking telephony", e)
                readPerSubscription()
            }
        if (check == CallCheck.IN_CALL) return check
        return withEmergencyCallback(check, emergencyCallbackModes())
    }

    /** Only reads the mode; nothing here starts or ends it. */
    private fun emergencyCallbackModes(): List<Boolean?> =
        try {
            val telephony = this.loadCachedInterface { telephony }
            CarrierModer(context).subscriptions.map { sub ->
                try {
                    telephony.getEmergencyCallbackMode(sub.subscriptionId)
                } catch (e: Throwable) {
                    Log.w(CALL_TAG, "getEmergencyCallbackMode failed", e)
                    null
                }
            }
        } catch (e: Throwable) {
            Log.w(CALL_TAG, "emergency callback mode unreadable", e)
            emptyList()
        }

    private fun readPerSubscription(): CallCheck =
        try {
            val telephony = this.loadCachedInterface { telephony }
            combineCallStates(
                CarrierModer(context).subscriptions.map { sub ->
                    try {
                        telephony.getCallStateForSubscription(sub.subscriptionId, SHELL_PACKAGE, null)
                    } catch (e: Throwable) {
                        Log.w(CALL_TAG, "getCallStateForSubscription failed", e)
                        null
                    }
                },
            )
        } catch (e: Throwable) {
            Log.w(CALL_TAG, "call state unreadable", e)
            CallCheck.UNKNOWN
        }
}
