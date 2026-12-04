package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Test

class SimBindingTest {
    private val a = "aaaaaaaa11111111"
    private val b = "bbbbbbbb22222222"
    private val c = "cccccccc33333333"

    @Test
    fun `unreadable ICCID falls back to the slot`() {
        assertEquals(BindingDecision.NoIdentity, decideBinding(0, null, mapOf(0 to a)))
        assertEquals(0, BindingDecision.NoIdentity.storageSlot(0))
    }

    @Test
    fun `own bucket in the same slot is applied without adopting`() {
        assertEquals(BindingDecision.Apply(0, adopt = false), decideBinding(0, a, mapOf(0 to a, 1 to b), setOf(a, b)))
    }

    @Test
    fun `settings from before binding are adopted by the first card seen`() {
        assertEquals(BindingDecision.Apply(1, adopt = true), decideBinding(1, b, mapOf(1 to null)))
    }

    @Test
    fun `upgrade from 2_1 with two SIMs adopts each slot for its card`() {
        val saved = mapOf<Int, String?>(0 to null, 1 to null)
        assertEquals(BindingDecision.Apply(0, adopt = true), decideBinding(0, a, saved, setOf(a, b)))
        assertEquals(BindingDecision.Apply(1, adopt = true), decideBinding(1, b, saved, setOf(a, b)))
    }

    @Test
    fun `another card in the slot is not configured and keeps the old settings aside`() {
        val decision = decideBinding(0, c, mapOf(0 to a))
        assertEquals(BindingDecision.UnknownSim(0, foreignSettings = true), decision)
        assertEquals(0, decision.storageSlot(0))
    }

    @Test
    fun `a card in a slot that never had settings is simply new`() {
        assertEquals(BindingDecision.UnknownSim(1, foreignSettings = false), decideBinding(1, b, mapOf(0 to a), setOf(a, b)))
    }

    @Test
    fun `swapped cards each follow their own settings`() {
        val saved = mapOf<Int, String?>(0 to a, 1 to b)
        // a now in slot 1, b in slot 0
        assertEquals(BindingDecision.Apply(1, adopt = false), decideBinding(0, b, saved, setOf(a, b)))
        assertEquals(BindingDecision.Apply(0, adopt = false), decideBinding(1, a, saved, setOf(a, b)))
    }

    @Test
    fun `card moved to an empty slot keeps its settings`() {
        assertEquals(BindingDecision.Apply(0, adopt = false), decideBinding(1, a, mapOf(0 to a), setOf(a)))
    }

    @Test
    fun `third card next to two configured ones is unknown`() {
        val saved = mapOf<Int, String?>(0 to a, 1 to b)
        // b removed, c inserted into slot 1; a still in slot 0
        assertEquals(BindingDecision.UnknownSim(1, foreignSettings = true), decideBinding(1, c, saved, setOf(a, c)))
        assertEquals(BindingDecision.Apply(0, adopt = false), decideBinding(0, a, saved, setOf(a, c)))
    }

    @Test
    fun `new card never takes the bucket of a card still in the phone`() {
        // a moved from slot 0 to slot 1, c inserted into slot 0; bucket 0 belongs to a
        val saved = mapOf<Int, String?>(0 to a, 1 to b)
        val decision = decideBinding(0, c, saved, setOf(a, c))
        assertEquals(BindingDecision.UnknownSim(1, foreignSettings = true), decision)
        assertEquals(1, decision.storageSlot(0))
    }

    @Test
    fun `new card picks an empty bucket when its slot belongs to a present card`() {
        val decision = decideBinding(0, c, mapOf(0 to a), setOf(a, c))
        assertEquals(BindingDecision.UnknownSim(1, foreignSettings = false), decision)
    }

    @Test
    fun `a bound bucket wins over adopting an unbound one`() {
        // Bucket 1 is a's, bucket 0 is unbound: a in slot 0 uses its own settings.
        assertEquals(BindingDecision.Apply(1, adopt = false), decideBinding(0, a, mapOf(0 to null, 1 to a), setOf(a)))
    }

    @Test
    fun `nothing saved at all`() {
        assertEquals(BindingDecision.UnknownSim(0, foreignSettings = false), decideBinding(0, a, emptyMap(), setOf(a)))
    }

    @Test
    fun `log shows at most 8 characters of the hash`() {
        assertEquals("aaaaaaaa", shortIdentity(a))
        assertEquals("unknown", shortIdentity(null))
    }
}
