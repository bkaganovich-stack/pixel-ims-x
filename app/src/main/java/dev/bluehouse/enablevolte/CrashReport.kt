package dev.bluehouse.enablevolte

/**
 * Reports of past crashes and ANRs (item 4). This file is the pure part: which exits to show,
 * the report text and the redaction of personal data. [CrashReports] reads the exits from
 * the system and shares the report; nothing is ever sent automatically.
 */

/** `ApplicationExitInfo.REASON_*` values; the class is API 30, the numbers are stable. */
const val EXIT_REASON_CRASH = 4
const val EXIT_REASON_CRASH_NATIVE = 5
const val EXIT_REASON_ANR = 6

private val REPORTED_REASONS = setOf(EXIT_REASON_CRASH, EXIT_REASON_CRASH_NATIVE, EXIT_REASON_ANR)

/** One process exit, as far as the report needs it. */
data class AppExit(
    val reason: Int,
    val timestamp: Long,
    val processName: String,
    val description: String?,
)

/** Crashes and ANRs newer than [lastSeen], newest first. Other exits (killed, low memory) are left out. */
fun newCrashExits(exits: List<AppExit>, lastSeen: Long): List<AppExit> =
    exits.filter { it.reason in REPORTED_REASONS && it.timestamp > lastSeen }.sortedByDescending { it.timestamp }

fun exitReasonName(reason: Int): String =
    when (reason) {
        EXIT_REASON_CRASH -> "Crash"
        EXIT_REASON_CRASH_NATIVE -> "Native crash"
        EXIT_REASON_ANR -> "ANR (not responding)"
        else -> "Exit reason $reason"
    }

/** What the report says about the app and the phone. */
data class ReportEnvironment(
    val appVersion: String,
    val versionCode: Int,
    val device: String,
    val android: String,
    val securityPatch: String,
    val imsStack: String,
)

/** Lines kept from an ANR trace and from the app log. */
const val REPORT_TRACE_LINES = 80
const val REPORT_LOG_LINES = 60

/**
 * The report text, already redacted. [exits] are the new exits, newest first, each with its
 * time formatted by the caller. [trace] is the start of the newest ANR trace, if any; [log]
 * is the app log, oldest entry first.
 */
fun buildCrashReport(
    env: ReportEnvironment,
    exits: List<Pair<AppExit, String>>,
    trace: String?,
    log: String,
): String {
    val text =
        buildString {
            appendLine("Pixel IMS X crash report")
            appendLine("App: ${env.appVersion} (${env.versionCode})")
            appendLine("Device: ${env.device}")
            appendLine("Android: ${env.android}, security patch ${env.securityPatch}")
            appendLine("IMS stack: ${env.imsStack}")
            appendLine()
            appendLine("--- Exits ---")
            for ((exit, time) in exits) {
                append("$time  ${exitReasonName(exit.reason)}  process ${exit.processName}")
                exit.description?.takeIf { it.isNotBlank() }?.let { append("  ($it)") }
                appendLine()
            }
            if (!trace.isNullOrBlank()) {
                appendLine()
                appendLine("--- ANR trace (first $REPORT_TRACE_LINES lines) ---")
                trace.lineSequence().take(REPORT_TRACE_LINES).forEach { appendLine(it) }
            }
            appendLine()
            appendLine("--- App log (last $REPORT_LOG_LINES lines) ---")
            log.lines().filter { it.isNotBlank() }.takeLast(REPORT_LOG_LINES).forEach { appendLine(it) }
        }
    return redactPersonalData(text)
}

private val EMAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")

// Digit runs are matched whole: not inside a longer number, a word or a dotted version.
private const val NOT_BEFORE = "(?<![\\w+])(?<!\\d\\.)"
private const val NOT_AFTER = "(?!\\w)(?!\\.\\d)"
private val ICCID = Regex("${NOT_BEFORE}89\\d{17,18}$NOT_AFTER")
private val IMSI = Regex("$NOT_BEFORE\\d{15}$NOT_AFTER")

// "+7 912 345-67-89", "+972-50-123-4567", "+79123456789", "+1 (202) 555-0123": up to two
// separators between digits, for " (" and ") ".
private val PHONE_INTERNATIONAL = Regex("(?<![\\w])\\+\\d(?:[\\s()-]{0,2}\\d){7,14}$NOT_AFTER")

// "8 (912) 345-67-89", "8-912-345-67-89" (Russian national format with separators).
private val PHONE_NATIONAL = Regex("${NOT_BEFORE}8[\\s-]?\\(?\\d{3}\\)?[\\s-]?\\d{3}[\\s-]\\d{2}[\\s-]\\d{2}$NOT_AFTER")

// A bare number of 10 to 14 digits ("89123456789", "0501234567").
private val PHONE_DIGITS = Regex("$NOT_BEFORE\\d{10,14}$NOT_AFTER")

/**
 * Masks e-mail addresses, ICCIDs, IMSIs and phone numbers. Versions (2.3.4), build numbers
 * (BP4A.251205.006), times, pids and short numbers stay as they are.
 */
fun redactPersonalData(text: String): String =
    text
        .replace(EMAIL, "[email]")
        .replace(ICCID, "[ICCID]")
        .replace(IMSI, "[IMSI]")
        .replace(PHONE_INTERNATIONAL, "[phone]")
        .replace(PHONE_NATIONAL, "[phone]")
        .replace(PHONE_DIGITS, "[phone]")
