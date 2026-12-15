package dev.bluehouse.enablevolte

import android.content.Context
import android.util.Log

private const val BACKUP_TAG = "PixelIMS:BackupCalling"

/**
 * Whether Android leaves Backup calling on.
 *
 * Since Android 15 the system settings own the per-SIM flag (cross_sim_calling_enabled).
 * Whenever a SIM page opens there, CrossSimCallingViewModel writes it for every SIM with
 * Wi-Fi calling and the Backup calling carrier config key: on if "Automatically switch
 * mobile data" (MOBILE_DATA_POLICY_AUTO_DATA_SWITCH) is on for a SIM other than the mobile
 * data one, off otherwise. Checked on a Pixel 11 (Android 17) with the switch off: opening
 * one SIM page turned the flag from 1 to 0 on both SIMs.
 *
 * The app only tells the user. It never turns the switch on by itself: that moves mobile
 * data to the other SIM when the signal is poor, which can cost money.
 */
enum class BackupCallingStatus {
    /** The switch is on: the flag stays on. */
    OK,

    /** The switch is off: the next visit to a SIM page in the system settings clears the flag. */
    WILL_BE_RESET,

    /** Backup calling is off, there is one SIM, or this system does not tie the two together. */
    NOT_APPLICABLE,

    /** Something could not be read; nothing is claimed. */
    UNKNOWN,
}

/**
 * [autoDataSwitch] is the answer of [combineAutoDataSwitch], [systemTiesThem] whether the
 * system settings derive the flag from it. It does not matter which SIM the screen is about:
 * the settings write the same value to the data SIM and to the others.
 */
fun backupCallingStatus(
    crossSimConfig: Boolean,
    userFlag: Boolean?,
    autoDataSwitch: Boolean?,
    systemTiesThem: Boolean?,
    activeSimCount: Int,
): BackupCallingStatus =
    when {
        !crossSimConfig || activeSimCount < 2 || systemTiesThem == false -> BackupCallingStatus.NOT_APPLICABLE
        systemTiesThem == null || autoDataSwitch == null -> BackupCallingStatus.UNKNOWN
        !autoDataSwitch -> BackupCallingStatus.WILL_BE_RESET
        userFlag == null -> BackupCallingStatus.UNKNOWN
        else -> BackupCallingStatus.OK
    }

/**
 * "Automatically switch mobile data" as CrossSimCallingViewModel sees it: on if it is on for
 * any SIM other than the mobile data one. [policies] is subscription id → the policy, null
 * where it could not be read.
 */
fun combineAutoDataSwitch(
    policies: Map<Int, Boolean?>,
    dataSubId: Int,
): Boolean? {
    val others = policies.filterKeys { it != dataSubId }.values
    return when {
        others.any { it == true } -> true
        others.any { it == null } -> null
        else -> false
    }
}

/** What [BackupCallingStatus] is made of, read for one SIM. */
data class BackupCallingState(
    val userFlag: Boolean?,
    val autoDataSwitch: Boolean?,
    val systemTiesThem: Boolean?,
    val activeSimCount: Int,
) {
    fun status(crossSimConfig: Boolean): BackupCallingStatus =
        backupCallingStatus(crossSimConfig, userFlag, autoDataSwitch, systemTiesThem, activeSimCount)
}

/** Only reads. Does Binder calls, so not for the main thread. */
object BackupCalling {
    private const val SETTINGS_PACKAGE = "com.android.settings"
    private const val TIE_RESOURCE = "config_auto_data_switch_enables_cross_sim_calling"

    fun read(
        context: Context,
        moder: SubscriptionModer,
    ): BackupCallingState {
        val subIds =
            try {
                CarrierModer(context).subscriptions.map { it.subscriptionId }
            } catch (e: Throwable) {
                Log.w(BACKUP_TAG, "could not list the SIMs", e)
                emptyList()
            }
        return BackupCallingState(
            userFlag = moder.isCrossSimUserFlagEnabled,
            autoDataSwitch = moder.autoDataSwitch(subIds),
            systemTiesThem = systemTiesThem(context),
            activeSimCount = subIds.size,
        )
    }

    /** False where the system settings have no such rule (Android 14 and older, other ROMs). */
    private fun systemTiesThem(context: Context): Boolean? =
        try {
            val resources = context.packageManager.getResourcesForApplication(SETTINGS_PACKAGE)
            val id = resources.getIdentifier(TIE_RESOURCE, "bool", SETTINGS_PACKAGE)
            id != 0 && resources.getBoolean(id)
        } catch (e: Throwable) {
            Log.w(BACKUP_TAG, "could not read $TIE_RESOURCE", e)
            null
        }
}
