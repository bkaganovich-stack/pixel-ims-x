package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Test

class TerrestrialFilterTest {
    private data class Sim(
        val subId: Int,
        val ntnOnly: Boolean,
    )

    @Test
    fun dropsSatelliteOnlyProfiles() {
        val sims = listOf(Sim(1, false), Sim(7, true), Sim(2, false))
        val (kept, skipped) = partitionTerrestrial(sims) { it.ntnOnly }
        assertEquals(listOf(1, 2), kept.map { it.subId })
        assertEquals(listOf(7), skipped.map { it.subId })
    }

    @Test
    fun keepsEverythingWithoutSatelliteProfiles() {
        val sims = listOf(Sim(1, false), Sim(2, false))
        val (kept, skipped) = partitionTerrestrial(sims) { it.ntnOnly }
        assertEquals(sims, kept)
        assertEquals(emptyList<Sim>(), skipped)
    }

    @Test
    fun emptyListStaysEmpty() {
        val (kept, skipped) = partitionTerrestrial(emptyList<Sim>()) { it.ntnOnly }
        assertEquals(emptyList<Sim>(), kept)
        assertEquals(emptyList<Sim>(), skipped)
    }
}
