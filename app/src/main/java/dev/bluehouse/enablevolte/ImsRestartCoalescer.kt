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

/** What [PendingImsResets.request] returns: the reset's future, and whether it was already queued. */
data class ResetRequest<F>(
    val future: F,
    val joined: Boolean,
)

/**
 * At most one queued, not yet started IMS reset per key: a second request while one waits
 * in the queue gets the same future instead of a second reset.
 *
 * A reset may only absorb requests for writes queued before it, since the queue runs in
 * order: the caller must [invalidate] the key whenever it queues other work for it (a config
 * write), so the next request queues a fresh reset after that write. A reset stops
 * accepting joiners when it calls `started`: right before the reset itself, after any wait
 * for the reset gate, since nothing else can run on the queue in that time.
 */
class PendingImsResets<F : Any> {
    private class Entry<F> {
        var future: F? = null
    }

    private val pending = HashMap<Int, Entry<F>>()

    /**
     * Joins the reset already queued for [key], or queues one through [enqueue]. The task
     * [enqueue] queues must call the `started` callback it is given right before it resets,
     * and again when it ends whatever happened (a second call does nothing).
     */
    fun request(
        key: Int,
        enqueue: (started: () -> Unit) -> F,
    ): ResetRequest<F> =
        synchronized(pending) {
            pending[key]?.future?.let { return ResetRequest(it, joined = true) }
            // Registered before queueing: a task that starts at once blocks in started()
            // until this block ends, then finds and removes its own entry.
            val entry = Entry<F>()
            pending[key] = entry
            val started = { synchronized(pending) { if (pending[key] === entry) pending.remove(key) } }
            val future =
                try {
                    enqueue(started)
                } catch (e: Throwable) {
                    pending.remove(key)
                    throw e
                }
            if (pending[key] === entry) entry.future = future
            ResetRequest(future, joined = false)
        }

    /** Work for [key] was queued after any pending reset; the next request must not join it. */
    fun invalidate(key: Int) {
        synchronized(pending) { pending.remove(key) }
    }

    /**
     * Queues other work for [key] through [enqueue] and drops the pending mark in one step.
     * Done apart, a reset requested from another thread (the coalescer's) between the two
     * would be registered ahead of the work and could then absorb the work's own reset.
     */
    fun <T> queueWork(
        key: Int,
        enqueue: () -> T,
    ): T =
        synchronized(pending) {
            pending.remove(key)
            enqueue()
        }
}
