package dev.bluehouse.enablevolte

/**
 * The "Advanced VoLTE" settings (item 2) are hidden until the user taps the version on the
 * Home screen [TAPS_TO_SHOW_ADVANCED] times, the way Android shows Developer options. Most
 * users never need them.
 */
const val TAPS_TO_SHOW_ADVANCED = 7

/** From this many taps on, each tap says how many are left. */
private const val TAPS_BEFORE_HINT = 3

/** What one tap on the version did. */
sealed interface AdvancedTap {
    /** Nothing to say yet. */
    data object Counting : AdvancedTap

    /** [left] more taps show the advanced settings. */
    data class Remaining(val left: Int) : AdvancedTap

    /** This tap showed them. */
    data object Shown : AdvancedTap

    /** They were already shown. */
    data object AlreadyShown : AdvancedTap
}

/** Counts taps on the version. Pure; the screen keeps one per visit. */
class AdvancedTapCounter(
    private val required: Int = TAPS_TO_SHOW_ADVANCED,
) {
    private var taps = 0

    fun tap(alreadyShown: Boolean): AdvancedTap {
        if (alreadyShown) return AdvancedTap.AlreadyShown
        taps++
        return when {
            taps >= required -> {
                taps = 0
                AdvancedTap.Shown
            }
            taps >= TAPS_BEFORE_HINT -> AdvancedTap.Remaining(required - taps)
            else -> AdvancedTap.Counting
        }
    }
}

/**
 * Whether [settings] has any advanced setting the user set (or an imported file brought).
 * The block then stays visible: a setting that is applied must never be out of sight.
 */
fun hasManagedAdvanced(settings: SubscriptionSettings?): Boolean =
    settings != null &&
        (
            settings.voLteProvisioned != null ||
                settings.voLteProvisioningNotRequired != null ||
                settings.voLteWhileRoaming != null ||
                settings.voWifiOnByDefault != null
        )
