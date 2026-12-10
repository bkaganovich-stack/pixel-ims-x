package dev.bluehouse.enablevolte

import kotlin.math.abs

/**
 * Overrides left on a slot by another card (item 3).
 *
 * The phone process keeps carrier config overrides per slot (`phoneId`), not per card:
 * `CarrierConfigLoader.clearConfigForPhone`, which runs when a SIM is removed, drops the
 * carrier's config but not `mOverrideConfigs`. Only `overrideConfig(null)` or a reboot
 * clears them. So a card swapped in without a reboot (a physical SIM, or another eSIM
 * profile) runs with the settings the app wrote for the previous card, 5G SA and VoNR
 * included. [SubscriptionModer] records, per slot, which card it last wrote for and in
 * which boot; the auto-apply run then clears the slot for a card it has nothing for.
 */

/** Which card the app last wrote overrides for on a slot, and in which boot. */
data class SlotWrite(
    val identity: String,
    val bootId: Long,
)

/**
 * True if the overrides on a slot were written by the app for another card in this boot,
 * and so belong to that card, not to the one in the slot now.
 *
 * Boot ids within [BOOT_ID_TOLERANCE_S] are the same boot (see [ImsResetGate]); a bigger
 * clock jump reads as another boot, which only means nothing is cleared.
 *
 * Never true when the current card is unknown (the ICCID could not be read: it may be the
 * same card), when the write was in an earlier boot (a reboot clears overrides), or when
 * another tool's overrides are on the slot: clearing them would undo that tool too.
 */
fun shouldClearLeftovers(
    lastWrite: SlotWrite?,
    currentIdentity: String?,
    currentBootId: Long,
    otherToolActive: Boolean,
): Boolean {
    if (lastWrite == null || currentIdentity == null || otherToolActive) return false
    if (abs(lastWrite.bootId - currentBootId) > BOOT_ID_TOLERANCE_S) return false
    return lastWrite.identity != currentIdentity
}
