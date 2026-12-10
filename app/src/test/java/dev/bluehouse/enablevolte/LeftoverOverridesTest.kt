package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LeftoverOverridesTest {
    private val boot = 1_765_000_000L
    private val writtenForA = SlotWrite("hash-a", boot)

    @Test
    fun clearsWhenAnotherCardWasWrittenInThisBoot() {
        assertTrue(shouldClearLeftovers(writtenForA, "hash-b", boot, otherToolActive = false))
    }

    @Test
    fun keepsTheSameCardsOverrides() {
        assertFalse(shouldClearLeftovers(writtenForA, "hash-a", boot, otherToolActive = false))
    }

    @Test
    fun nothingWrittenOnTheSlot() {
        assertFalse(shouldClearLeftovers(null, "hash-b", boot, otherToolActive = false))
    }

    @Test
    fun writtenInAnEarlierBoot() {
        // A reboot drops in-memory overrides, so an old record means nothing is left.
        assertFalse(shouldClearLeftovers(SlotWrite("hash-a", boot - 3_600), "hash-b", boot, otherToolActive = false))
    }

    @Test
    fun smallClockShiftIsStillThisBoot() {
        val shifted = SlotWrite("hash-a", boot - BOOT_ID_TOLERANCE_S)
        assertTrue(shouldClearLeftovers(shifted, "hash-b", boot, otherToolActive = false))
        val tooFar = SlotWrite("hash-a", boot + BOOT_ID_TOLERANCE_S + 1)
        assertFalse(shouldClearLeftovers(tooFar, "hash-b", boot, otherToolActive = false))
    }

    @Test
    fun unknownCurrentCardIsLeftAlone() {
        // The ICCID could not be read: it may well be the same card.
        assertFalse(shouldClearLeftovers(writtenForA, null, boot, otherToolActive = false))
    }

    @Test
    fun anotherToolsOverridesAreNotCleared() {
        assertFalse(shouldClearLeftovers(writtenForA, "hash-b", boot, otherToolActive = true))
    }

    @Test
    fun cardsSwappedBetweenSlotsGetTheirOwnSettingsAndNoClear() {
        // A sat in slot 0 and B in slot 1; now B is in slot 0 and A in slot 1. Both are known,
        // so the auto-apply run takes the Apply branch and never asks shouldClearLeftovers.
        val saved = mapOf(0 to "hash-a", 1 to "hash-b")
        val present = setOf("hash-a", "hash-b")
        assertEquals(BindingDecision.Apply(1, adopt = false), decideBinding(0, "hash-b", saved, present))
        assertEquals(BindingDecision.Apply(0, adopt = false), decideBinding(1, "hash-a", saved, present))
    }
}
