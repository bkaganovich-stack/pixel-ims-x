package dev.bluehouse.enablevolte

import android.app.Application
import android.util.Log
import rikka.shizuku.Shizuku

private const val APP_TAG = "PixelIMS:Application"

/**
 * Catches the moment Shizuku becomes available and queues a re-apply.
 *
 * This is what makes auto-apply work on a non-rooted device. ShizukuProvider — already
 * declared in the manifest but never acted on until now — is called by the daemon when it
 * starts, which starts our process even if nothing else has. Registering the sticky
 * listener here means we react whenever that happens: two seconds after boot or two hours,
 * neither of which a boot-time service could have waited for.
 */
class PixelImsApplication : Application() {
    private val binderReceivedListener =
        Shizuku.OnBinderReceivedListener {
            val repo = SettingsRepository(this)
            if (!repo.autoApplyEnabled) return@OnBinderReceivedListener
            if (!repo.needsApply()) {
                Log.d(APP_TAG, "Shizuku up, but settings already applied this boot")
                return@OnBinderReceivedListener
            }
            BootLog.append(this, APP_TAG, "Shizuku binder received, queueing auto-apply")
            AutoApplyWorker.enqueueWhenReady(this)
        }

    override fun onCreate() {
        super.onCreate()

        // During the move from the old Pixel IMS, LegacyExportInstrumentation runs in the old
        // app's process, where this class may be loaded too. Do nothing there.
        if (packageName != BuildConfig.APPLICATION_ID) return

        recordUncaughtCrashes()

        // Needed before any telephony call, and this process may be started by
        // ShizukuProvider with no Activity ever created.
        HiddenApiAccess.ensure(this)

        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            // Cached telephony interfaces are wrapped for the Shizuku that just died; start over.
            Shizuku.addBinderDeadListener { InterfaceCache.cache.clear() }
        } catch (e: Throwable) {
            Log.w(APP_TAG, "Could not register Shizuku listener", e)
        }
    }

    /**
     * Writes an uncaught exception to the app log before the process dies. The system keeps
     * no stack trace for a Java crash (only for an ANR), and the crash report (item 4) takes
     * the end of this log.
     */
    private fun recordUncaughtCrashes() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                BootLog.append(this, APP_TAG, "Uncaught exception in thread ${thread.name}: ${crashSummary(e)}")
            } catch (_: Throwable) {
                // Never stand between the crash and the system's handler.
            }
            previous?.uncaughtException(thread, e)
        }
    }
}

/** The exception, its causes and their first frames, short enough for the log. */
internal fun crashSummary(e: Throwable, framesPerCause: Int = 8, maxCauses: Int = 3): String =
    generateSequence(e) { it.cause?.takeIf { cause -> cause !== it } }
        .take(maxCauses)
        .joinToString("\nCaused by: ") { t ->
            "${t.javaClass.name}: ${t.message}" +
                t.stackTrace.take(framesPerCause).joinToString("") { "\n  at $it" }
        }
