package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseTagTest {
    @Test
    fun oldTagsWithVAndNewPlainTagsBothParse() {
        assertEquals(parseReleaseTag("2.3.2"), parseReleaseTag("v2.3.2"))
    }

    @Test
    fun plainTagIsNewerThanOldVTag() {
        // 2.3.2 checks for updates against the plain tag of 2.3.3.
        assertTrue(parseReleaseTag("2.3.3")!! > parseReleaseTag("v2.3.2")!!)
        assertTrue(parseReleaseTag("2.4.0")!! > parseReleaseTag("2.3.10")!!)
    }

    @Test
    fun unexpectedTagGivesNull() {
        assertNull(parseReleaseTag("x2.3.3"))
        assertNull(parseReleaseTag("0.0"))
    }
}
