package dev.bluehouse.enablevolte

import android.content.Context
import android.telephony.SubscriptionInfo

/**
 * Which saved settings, if any, belong to the SIM card found in a slot.
 *
 * Settings are stored in per-slot buckets (`slot_N_*` in [SettingsRepository]), each tagged
 * with a hash of the ICCID of the card it was saved for. A card gets the bucket carrying its
 * own hash, wherever it sits now; an unknown card gets nothing until the user decides.
 */
sealed interface BindingDecision {
    /**
     * Apply the settings saved in bucket [fromSlot]. [adopt]: the bucket has no hash yet
     * (settings from 2.1.x or earlier, or an import), so tag it with this card's hash.
     */
    data class Apply(
        val fromSlot: Int,
        val adopt: Boolean,
    ) : BindingDecision

    /**
     * Nothing is saved for this card. [slot] is the bucket its settings would go into.
     * [foreignSettings]: that bucket holds another card's settings, which the user may take
     * over or discard; until then nothing is applied or saved for this card.
     */
    data class UnknownSim(
        val slot: Int,
        val foreignSettings: Boolean,
    ) : BindingDecision

    /** The ICCID could not be read: fall back to the slot, as up to 2.1.x. */
    data object NoIdentity : BindingDecision
}

/** Buckets that exist: export, import and the old per-slot storage all use slots 0 and 1. */
private val STORAGE_SLOTS = listOf(0, 1)

/**
 * Decides which saved settings belong to the card in [currentSlot].
 *
 * @param currentIdentity hash of this card's ICCID, or null if it could not be read
 * @param saved bucket → hash of its card, for every bucket that holds settings;
 *   a null hash means settings saved before SIM binding existed
 * @param presentIdentities hashes of all cards in the phone right now, this one included;
 *   a bucket bound to one of the others is never handed to this card
 */
fun decideBinding(
    currentSlot: Int,
    currentIdentity: String?,
    saved: Map<Int, String?>,
    presentIdentities: Set<String> = emptySet(),
): BindingDecision {
    if (currentIdentity == null) return BindingDecision.NoIdentity

    saved.entries
        .filter { it.value == currentIdentity }
        .minByOrNull { if (it.key == currentSlot) -1 else it.key }
        ?.let { return BindingDecision.Apply(it.key, adopt = false) }

    // Migration: the first card seen in a slot whose settings predate binding owns them.
    if (saved.containsKey(currentSlot) && saved[currentSlot] == null) {
        return BindingDecision.Apply(currentSlot, adopt = true)
    }

    val others = presentIdentities - currentIdentity
    fun claimedByAnotherCard(slot: Int) = saved[slot]?.let { it in others } == true

    val candidates = listOf(currentSlot) + (STORAGE_SLOTS + saved.keys).distinct().sorted().filter { it != currentSlot }
    // With two slots there is always a free bucket; the fallback only guards odd input.
    val slot = candidates.firstOrNull { !claimedByAnotherCard(it) } ?: currentSlot
    return BindingDecision.UnknownSim(slot, foreignSettings = saved.containsKey(slot))
}

/** The bucket this card's settings are read from and saved to. */
fun BindingDecision.storageSlot(currentSlot: Int): Int =
    when (this) {
        is BindingDecision.Apply -> fromSlot
        is BindingDecision.UnknownSim -> slot
        BindingDecision.NoIdentity -> currentSlot
    }

/** First 8 characters of an identity hash, the most that may appear in a log. */
fun shortIdentity(identity: String?): String = identity?.take(8) ?: "unknown"

/** One active SIM together with what [decideBinding] says about it. */
data class ResolvedSim(
    val subscriptionId: Int,
    val slot: Int,
    val identity: String?,
    val decision: BindingDecision,
) {
    val storageSlot: Int get() = decision.storageSlot(slot)

    /** Settings must not be saved or applied until the user picks an option. */
    val awaitsChoice: Boolean get() = decision is BindingDecision.UnknownSim && decision.foreignSettings
}

/**
 * Reads the ICCID hash of every subscription in [subscriptions] and decides each one's
 * binding. Does not write anything: adopting a bucket is up to the caller.
 */
fun resolveSims(
    context: Context,
    repo: SettingsRepository,
    subscriptions: List<SubscriptionInfo>,
): List<ResolvedSim> {
    val identities =
        subscriptions.associate { it.subscriptionId to SubscriptionModer(context, it.subscriptionId).simIdentityOrNull() }
    val present = identities.values.filterNotNull().toSet()
    val saved = repo.savedBindings()
    return subscriptions.map {
        val identity = identities[it.subscriptionId]
        ResolvedSim(it.subscriptionId, it.simSlotIndex, identity, decideBinding(it.simSlotIndex, identity, saved, present))
    }
}

/** Like [resolveSims] for one subscription, still taking the other SIMs into account. */
fun resolveSim(
    context: Context,
    repo: SettingsRepository,
    subscriptionId: Int,
): ResolvedSim? {
    val subscriptions = CarrierModer(context).subscriptions
    return resolveSims(context, repo, subscriptions).firstOrNull { it.subscriptionId == subscriptionId }
}
