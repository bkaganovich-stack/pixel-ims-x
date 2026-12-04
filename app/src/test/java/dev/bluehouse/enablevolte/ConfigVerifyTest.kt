package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigVerifyTest {
    private val volte = "carrier_volte_available_bool"
    private val nr = "carrier_nr_availabilities_int_array"
    private val spn = "wfc_spn_format_idx_int"

    @Test
    fun `everything read back as written`() {
        val wanted = mapOf<String, Any?>(volte to true, spn to 1)
        assertTrue(diffConfig(mapOf(volte to false), wanted, mapOf(volte to true, spn to 1)).isEmpty())
    }

    @Test
    fun `boolean the system rewrote is reported with all three values`() {
        val diff = diffConfig(mapOf(volte to false), mapOf(volte to true), mapOf(volte to false))
        assertEquals(listOf(KeyChange(volte, false, true, false)), diff)
    }

    @Test
    fun `int arrays with the same content match in any order`() {
        val wanted = mapOf<String, Any?>(nr to intArrayOf(1, 2))
        assertTrue(diffConfig(emptyMap(), wanted, mapOf(nr to intArrayOf(2, 1))).isEmpty())
        assertEquals(1, diffConfig(emptyMap(), wanted, mapOf(nr to intArrayOf(1))).size)
    }

    @Test
    fun `string arrays compare by content`() {
        assertTrue(configValuesEqual(arrayOf("a", "b"), arrayOf("a", "b")))
        assertTrue(!configValuesEqual(arrayOf("a", "b"), arrayOf("b", "a")))
    }

    @Test
    fun `key missing after the write is a mismatch`() {
        val diff = diffConfig(emptyMap(), mapOf(spn to 3), emptyMap())
        assertEquals(listOf(KeyChange(spn, null, 3, null)), diff)
    }

    @Test
    fun `changed keys leave out values that were already right`() {
        val before = mapOf<String, Any?>(volte to true, spn to 0, nr to intArrayOf(2, 1))
        val wanted = mapOf<String, Any?>(volte to true, spn to 1, nr to intArrayOf(1, 2))
        assertEquals(listOf(spn), changedKeys(before, wanted).map { it.key })
    }

    @Test
    fun `log lines say verified only when nothing differs`() {
        val changed = listOf(KeyChange(volte, false, true, true))
        assertEquals(
            listOf("slot 0: changed: $volte false→true", "slot 0: applied and verified"),
            applyResultLines(0, changed, emptyList()),
        )
        assertEquals(listOf("slot 1: applied and verified"), applyResultLines(1, emptyList(), emptyList()))

        val lines = applyResultLines(1, emptyList(), listOf(KeyChange(volte, false, true, false)))
        assertEquals(listOf("slot 1: applied, 1 key(s) did not take: $volte (wanted true, got false)"), lines)
    }

    @Test
    fun `long lists and long values are cut`() {
        val many = (1..7).map { KeyChange("k$it", null, it, null) }
        val line = applyResultLines(0, emptyList(), many).single()
        assertTrue(line, line.startsWith("slot 0: applied, 7 key(s) did not take: k1 (wanted 1, got unset)"))
        assertTrue(line, line.endsWith("k5 (wanted 5, got unset), +2 more"))

        val ua = "#MANUFACTURE#_#MODEL#_Android #AV#_#BUILD#_and_some_more"
        assertEquals(40, formatConfigValue(ua).length)
        assertTrue(formatConfigValue(ua).endsWith("…"))
        assertEquals("[1, 2]", formatConfigValue(intArrayOf(1, 2)))
    }
}
