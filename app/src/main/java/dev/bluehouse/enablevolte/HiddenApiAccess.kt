package dev.bluehouse.enablevolte

import android.content.Context
import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.util.concurrent.atomic.AtomicBoolean

private const val HIDDEN_API_TAG = "PixelIMS:HiddenApi"

/**
 * Runs [grant] at most once, however many times and from however many threads [run] is
 * called. An exception from [grant] goes to [onError] and is not thrown; it still counts
 * as the one run. Pure, so the once-only rule has a JVM test.
 */
class OnceGate(
    private val grant: () -> Unit,
    private val onError: (Throwable) -> Unit,
) {
    private val done = AtomicBoolean(false)

    fun run() {
        if (!done.compareAndSet(false, true)) return
        try {
            grant()
        } catch (e: Throwable) {
            onError(e)
        }
    }
}

/**
 * Hidden API exemptions for this process, granted once. [PixelImsApplication] calls it
 * before any telephony call; the QS tiles call it too, in case their process starts some
 * other way. Android 17 warns that repeated grants may be ignored or refused later.
 */
object HiddenApiAccess {
    @Volatile private var context: Context? = null

    private val gate =
        OnceGate(
            grant = {
                // "L" for classes, "I" for interfaces: every hidden telephony type we use.
                // One call with both prefixes: each call ends in its own
                // VMRuntime.setHiddenApiExemptions, and Android 17 warns on the second.
                val ok = HiddenApiBypass.addHiddenApiExemptions("L", "I")
                if (!ok) {
                    Log.w(HIDDEN_API_TAG, "addHiddenApiExemptions returned false")
                    context?.let { BootLog.append(it, HIDDEN_API_TAG, "addHiddenApiExemptions returned false") }
                }
            },
            onError = { e ->
                Log.e(HIDDEN_API_TAG, "addHiddenApiExemptions failed", e)
                context?.let { BootLog.appendError(it, HIDDEN_API_TAG, "addHiddenApiExemptions failed", e) }
            },
        )

    /** [context], when given, lets a failure reach the boot log as well as logcat. */
    fun ensure(context: Context? = null) {
        if (context != null && this.context == null) this.context = context.applicationContext ?: context
        gate.run()
    }
}
