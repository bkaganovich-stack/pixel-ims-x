package dev.bluehouse.enablevolte

/**
 * Three separate facts about VoLTE on one SIM, as the system reports them; null = unreadable.
 *
 * They are easy to mix up: IMS registered over Wi-Fi says nothing about calls over LTE, and a
 * carrier config that allows VoLTE does not mean IMS has registered.
 */
data class VoLteStatus(
    /** carrier_volte_available_bool in the config in force now. */
    val allowedByConfig: Boolean? = null,
    val imsRegistered: Boolean? = null,
    /** ImsRegistrationImplBase.REGISTRATION_TECH_* */
    val imsTech: Int? = null,
    /** The MMTEL voice capability over LTE. Only ever true while IMS is registered over LTE. */
    val voiceOverLte: Boolean? = null,
) {
    val calls: VoLteCalls get() = voLteCalls(imsRegistered, imsTech, voiceOverLte)
}

/** Whether a call made now would go over LTE. */
enum class VoLteCalls {
    AVAILABLE,

    /** Registered over LTE, but without voice (SMS only, for example). */
    NO_VOICE,

    /** IMS is on Wi-Fi or the other SIM's data; VoLTE cannot be judged until it moves to LTE. */
    IMS_ON_WIFI,

    /** IMS is on 5G: the voice capability over LTE is not in use now. */
    IMS_ON_5G,
    NOT_REGISTERED,
    UNKNOWN,
}

// ImsRegistrationImplBase.REGISTRATION_TECH_*, repeated here to keep this file free of Android.
private const val TECH_LTE = 0
private const val TECH_IWLAN = 1
private const val TECH_CROSS_SIM = 2
private const val TECH_NR = 3

fun voLteCalls(
    imsRegistered: Boolean?,
    imsTech: Int?,
    voiceOverLte: Boolean?,
): VoLteCalls =
    when (imsRegistered) {
        null -> VoLteCalls.UNKNOWN
        false -> VoLteCalls.NOT_REGISTERED
        true ->
            when (imsTech) {
                TECH_LTE ->
                    when (voiceOverLte) {
                        true -> VoLteCalls.AVAILABLE
                        false -> VoLteCalls.NO_VOICE
                        null -> VoLteCalls.UNKNOWN
                    }
                TECH_IWLAN, TECH_CROSS_SIM -> VoLteCalls.IMS_ON_WIFI
                TECH_NR -> VoLteCalls.IMS_ON_5G
                else -> VoLteCalls.UNKNOWN
            }
    }

/** Network IMS is registered over, or null when it is not known. The names need no translation. */
fun imsTechName(tech: Int?): String? =
    when (tech) {
        TECH_LTE -> "LTE"
        TECH_IWLAN -> "Wi-Fi"
        TECH_CROSS_SIM -> "Backup calling"
        TECH_NR -> "5G"
        else -> null
    }
