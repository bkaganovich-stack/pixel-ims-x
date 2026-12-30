package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoLteStatusTest {
    @Test
    fun voLteNeedsRegistrationOverLteAndVoice() {
        assertEquals(VoLteCalls.AVAILABLE, voLteCalls(true, 0, true))
        assertEquals(VoLteCalls.NO_VOICE, voLteCalls(true, 0, false))
        assertEquals(VoLteCalls.UNKNOWN, voLteCalls(true, 0, null))
    }

    @Test
    fun registrationOverWifiIsNeverVoLte() {
        for (voice in listOf(true, false, null)) {
            assertEquals(VoLteCalls.IMS_ON_WIFI, voLteCalls(true, 1, voice))
            assertEquals(VoLteCalls.IMS_ON_WIFI, voLteCalls(true, 2, voice))
        }
    }

    @Test
    fun registrationOver5gIsNotVoLteEither() {
        assertEquals(VoLteCalls.IMS_ON_5G, voLteCalls(true, 3, false))
    }

    @Test
    fun noRegistrationMeansNoVoLteWhateverTheConfigSays() {
        assertEquals(VoLteCalls.NOT_REGISTERED, VoLteStatus(allowedByConfig = true, imsRegistered = false).calls)
        assertEquals(VoLteCalls.NOT_REGISTERED, voLteCalls(false, 0, true))
    }

    @Test
    fun unreadableStateIsUnknown() {
        assertEquals(VoLteCalls.UNKNOWN, VoLteStatus(allowedByConfig = true).calls)
        assertEquals(VoLteCalls.UNKNOWN, voLteCalls(true, null, true))
        assertEquals(VoLteCalls.UNKNOWN, voLteCalls(true, -1, true))
        assertNull(imsTechName(-1))
        assertNull(imsTechName(null))
    }
}
