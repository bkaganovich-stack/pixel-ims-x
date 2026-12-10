package dev.bluehouse.enablevolte

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresApi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Reads past crashes and ANRs of this app from the system and shares a report (item 4). */
object CrashReports {
    private const val TAG = "PixelIMS:CrashReports"
    private const val MAX_EXITS = 5

    // An ANR trace can be megabytes; read at most this much before cutting to lines.
    private const val MAX_TRACE_CHARS = 64_000

    /** The system keeps exit reasons from Android 11. */
    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /** New crashes and ANRs since the user last dismissed the card; empty below Android 11. */
    fun pending(context: Context): List<AppExit> {
        if (!supported) return emptyList()
        return newCrashExits(readExits(context).map { it.first }, SettingsRepository(context).lastSeenExitTimestamp)
    }

    /** Hides the card until a newer crash or ANR happens. */
    fun dismiss(context: Context, exits: List<AppExit>) {
        val newest = exits.maxOfOrNull { it.timestamp } ?: return
        val repo = SettingsRepository(context)
        if (newest > repo.lastSeenExitTimestamp) repo.lastSeenExitTimestamp = newest
    }

    fun formatTime(timestamp: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestamp))

    /** The redacted report for [exits] (from [pending]), as an `ACTION_SEND` chooser. */
    fun shareIntent(context: Context, exits: List<AppExit>): Intent {
        val report = buildReport(context, exits)
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Pixel IMS X ${BuildConfig.VERSION_NAME} crash report")
                putExtra(Intent.EXTRA_TEXT, report)
            }
        return Intent.createChooser(send, null)
    }

    fun buildReport(context: Context, exits: List<AppExit>): String {
        val env =
            ReportEnvironment(
                appVersion = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
                device = "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
                android = "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}, build ${Build.ID})",
                securityPatch = Build.VERSION.SECURITY_PATCH,
                imsStack = ImsStackDetector.get(context).name,
            )
        val newestAnr = exits.firstOrNull { it.reason == EXIT_REASON_ANR }
        val trace = newestAnr?.let { readTrace(context, it) }
        return buildCrashReport(env, exits.map { it to formatTime(it.timestamp) }, trace, BootLog.read(context))
    }

    private fun readExits(context: Context): List<Pair<AppExit, ApplicationExitInfo?>> {
        if (!supported) return emptyList()
        return try {
            readExitsR(context)
        } catch (e: Exception) {
            BootLog.appendError(context, TAG, "Could not read exit reasons", e)
            emptyList()
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun readExitsR(context: Context): List<Pair<AppExit, ApplicationExitInfo?>> {
        val am = context.getSystemService(ActivityManager::class.java) ?: return emptyList()
        return am.getHistoricalProcessExitReasons(context.packageName, 0, MAX_EXITS).map {
            AppExit(it.reason, it.timestamp, it.processName, it.description) to it
        }
    }

    /** The start of the ANR trace the system kept for [exit], or null. Native tombstones are binary and skipped. */
    private fun readTrace(context: Context, exit: AppExit): String? {
        if (!supported || exit.reason != EXIT_REASON_ANR) return null
        return try {
            val info = readExits(context).firstOrNull { it.first == exit }?.second ?: return null
            readTraceR(info)
        } catch (e: Exception) {
            BootLog.appendError(context, TAG, "Could not read the ANR trace", e)
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun readTraceR(info: ApplicationExitInfo): String? =
        info.traceInputStream?.bufferedReader()?.use { reader ->
            val buf = CharArray(MAX_TRACE_CHARS)
            val n = reader.read(buf)
            if (n <= 0) null else String(buf, 0, n).lineSequence().take(REPORT_TRACE_LINES).joinToString("\n")
        }
}
