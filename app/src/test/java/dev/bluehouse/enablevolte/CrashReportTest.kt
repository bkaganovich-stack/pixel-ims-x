package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReportTest {
    @Test
    fun masksEmail() {
        assertEquals("from [email] today", redactPersonalData("from someone.name+tag@example.co.uk today"))
    }

    @Test
    fun masksIccid() {
        assertEquals("iccid=[ICCID]", redactPersonalData("iccid=8970101820123456789"))
        assertEquals("[ICCID] end", redactPersonalData("89972191201234567890 end"))
    }

    @Test
    fun masksImsi() {
        assertEquals("imsi [IMSI]", redactPersonalData("imsi 250019358123456"))
    }

    @Test
    fun masksPhoneNumbers() {
        assertEquals("call [phone]", redactPersonalData("call +7 912 345-67-89"))
        assertEquals("call [phone]", redactPersonalData("call +972-50-123-4567"))
        assertEquals("call [phone]", redactPersonalData("call +79123456789"))
        assertEquals("call [phone]", redactPersonalData("call +1 (202) 555-0123"))
        assertEquals("call [phone]", redactPersonalData("call +7 (912) 345-67-89"))
        assertEquals("call [phone] now", redactPersonalData("call +44 (20) 7946 0958 now"))
        assertEquals("call [phone]", redactPersonalData("call 8 (912) 345-67-89"))
        assertEquals("call [phone]", redactPersonalData("call 8-912-345-67-89"))
        assertEquals("call [phone]", redactPersonalData("call 0501234567"))
        assertEquals("call [phone].", redactPersonalData("call 89123456789."))
        assertEquals("(imsi [IMSI]).", redactPersonalData("(imsi 250019358123456)."))
        assertEquals("ratio 1234567890.5", redactPersonalData("ratio 1234567890.5"))
    }

    @Test
    fun masksDataInsideATrace() {
        val trace =
            """
            "main" prio=5 tid=1 Blocked
              at dev.bluehouse.enablevolte.SubscriptionModer.number(Moder.kt:120)
              - msisdn=+79123456789 iccid=8970101820123456789 imsi=250019358123456
            """.trimIndent()
        val out = redactPersonalData(trace)
        assertFalse(out.contains("79123456789"))
        assertFalse(out.contains("8970101820123456789"))
        assertFalse(out.contains("250019358123456"))
        assertTrue(out.contains("Moder.kt:120"))
        assertTrue(out.contains("tid=1"))
    }

    @Test
    fun leavesVersionsBuildsAndTimesAlone() {
        val text =
            listOf(
                "App: 2.3.4 (34)",
                "Android: 17 (SDK 37, build BP4A.251205.006), security patch 2026-11-05",
                "12-10 12:20:25.736 [PixelIMS:Worker] wrote 29 keys, pid 23205",
                "2026-12-10 12:19:35  Crash  process io.github.bkaganovich_stack.pixelimsx",
                "ICCID hash 3fa2b9c1, sysTid=12345, at 0x7a3b2c1d0e",
                "kernel 6.1.99-android14-11-g1a2b3c4d build 1.2.3456789012",
            ).joinToString("\n")
        assertEquals(text, redactPersonalData(text))
    }

    @Test
    fun picksOnlyNewCrashesAndAnrsNewestFirst() {
        val exits =
            listOf(
                AppExit(EXIT_REASON_CRASH, 100, "p", null),
                AppExit(EXIT_REASON_ANR, 300, "p", "input dispatching timed out"),
                AppExit(10, 400, "p", "user requested"), // REASON_USER_REQUESTED
                AppExit(3, 500, "p", null), // REASON_LOW_MEMORY
                AppExit(EXIT_REASON_CRASH_NATIVE, 200, "p:broker", null),
            )
        assertEquals(listOf(300L, 200L, 100L), newCrashExits(exits, 0).map { it.timestamp })
        assertEquals(listOf(300L), newCrashExits(exits, 200).map { it.timestamp })
        assertTrue(newCrashExits(exits, 300).isEmpty())
    }

    @Test
    fun reportHasEnvironmentExitsTraceAndLogAndIsRedacted() {
        val env = ReportEnvironment("2.4.0", 35, "Google Pixel 11 Pro XL (tegu)", "17 (SDK 37)", "2026-11-05", "AOSP_IMSSTACK")
        val anr = AppExit(EXIT_REASON_ANR, 1, "io.github.bkaganovich_stack.pixelimsx", "Input dispatching timed out")
        val log = (1..100).joinToString("\n") { "12-10 12:00:%02d [T] line $it".format(it % 60) } + "\nnumber +79123456789"
        val trace = (1..200).joinToString("\n") { "frame $it" }
        val report = buildCrashReport(env, listOf(anr to "2026-12-10 12:20:25"), trace, log)
        assertTrue(report.contains("App: 2.4.0 (35)"))
        assertTrue(report.contains("2026-12-10 12:20:25  ANR (not responding)  process io.github.bkaganovich_stack.pixelimsx  (Input dispatching timed out)"))
        assertTrue(report.contains("frame $REPORT_TRACE_LINES\n"))
        assertFalse(report.contains("frame ${REPORT_TRACE_LINES + 1}\n"))
        assertFalse(report.contains("line 40\n"))
        assertTrue(report.contains("line 100\n"))
        assertTrue(report.contains("number [phone]"))
        assertFalse(report.contains("79123456789"))
    }

    @Test
    fun reportWithoutTraceHasNoTraceSection() {
        val env = ReportEnvironment("2.4.0", 35, "d", "a", "p", "SHANNON")
        val report = buildCrashReport(env, listOf(AppExit(EXIT_REASON_CRASH, 1, "p", null) to "t"), null, "")
        assertFalse(report.contains("ANR trace"))
        assertTrue(report.contains("t  Crash  process p\n"))
    }

    @Test
    fun crashSummaryKeepsCausesAndFirstFrames() {
        val root = IllegalArgumentException("bad key")
        val e = IllegalStateException("apply failed", root)
        val summary = crashSummary(e, framesPerCause = 2)
        assertTrue(summary.startsWith("java.lang.IllegalStateException: apply failed\n  at "))
        assertTrue(summary.contains("\nCaused by: java.lang.IllegalArgumentException: bad key"))
        assertEquals(4, summary.lines().count { it.startsWith("  at ") })
    }
}
