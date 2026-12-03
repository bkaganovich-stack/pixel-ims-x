package dev.bluehouse.enablevolte

import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Runs one action per key, [delayMs] after the last [schedule] call for that key.
 *
 * Why: two IMS resets a fraction of a second apart can leave AOSP ImsStack (Pixel 11)
 * without its SMS transport until the next reboot ("ImsSmsImpl.sendSms failed: mSmsTL is
 * null"), while a single reset after the config writes settle works. One tap on the
 * VoWiFi switch, or a quick off-and-on of a switch, used to cause exactly that.
 */
class ImsRestartCoalescer(
    private val delayMs: Long,
    private val scheduler: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "PixelIMS-ims-restart").apply { isDaemon = true }
        },
) {
    private val pending = HashMap<Int, ScheduledFuture<*>>()

    fun schedule(
        key: Int,
        action: () -> Unit,
    ) {
        synchronized(pending) {
            pending.remove(key)?.cancel(false)
            pending[key] =
                scheduler.schedule({
                    synchronized(pending) { pending.remove(key) }
                    action()
                }, delayMs, TimeUnit.MILLISECONDS)
        }
    }
}
