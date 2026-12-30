package dev.bluehouse.enablevolte

/**
 * Whether the VoIMS opt-in alone, without our carrier config override, is enough for VoLTE
 * calls after a reboot. See docs/research/persistent-volte.
 */
enum class PersistentVoLteSupport {
    /** Shannon (Pixel 6-10): the feature was made for it. Calls after a reboot are not tested yet. */
    EXPECTED,

    /**
     * AOSP ImsStack (Pixel 11): it decides by carrier_volte_available_bool only. The opt-in just
     * keeps the VoLTE switch on in the SIM settings, while IMS never registers and calls fall
     * back to 2G/3G until Shizuku starts and the override is back.
     */
    UNSUPPORTED,

    /** An IMS stack we do not recognise: promise nothing. */
    UNKNOWN,
}

val ImsStack.persistentVoLteSupport: PersistentVoLteSupport
    get() =
        when (this) {
            ImsStack.SHANNON -> PersistentVoLteSupport.EXPECTED
            ImsStack.AOSP_IMSSTACK -> PersistentVoLteSupport.UNSUPPORTED
            ImsStack.UNKNOWN -> PersistentVoLteSupport.UNKNOWN
        }

/** What the SIM screen offers for persistent VoLTE. */
enum class PersistentVoLteControl {
    /** The usual on/off switch. */
    SWITCH,

    /** The opt-in is on without effect and its original value is known: offer to put it back. */
    RESTORE_ORIGINAL,

    /** The opt-in is on without effect and the original value is not known: only turning it off. */
    TURN_OFF,

    /** Nothing to offer, only the explanation. */
    NONE,
}

fun persistentVoLteControl(
    support: PersistentVoLteSupport,
    optInEnabled: Boolean,
    canRestore: Boolean,
): PersistentVoLteControl =
    when {
        support != PersistentVoLteSupport.UNSUPPORTED -> PersistentVoLteControl.SWITCH
        !optInEnabled -> PersistentVoLteControl.NONE
        canRestore -> PersistentVoLteControl.RESTORE_ORIGINAL
        else -> PersistentVoLteControl.TURN_OFF
    }

/**
 * The opt-in value to put back when the user asks for it, or null when there is none: no
 * [backup], or the opt-in was already on before this app first touched it.
 */
fun optInToRestore(backup: OptInBackup?): Int? = backup?.optIn?.takeIf { it != 1 }
