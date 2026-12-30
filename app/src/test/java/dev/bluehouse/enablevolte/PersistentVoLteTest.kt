package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersistentVoLteTest {
    private fun backup(optIn: Int) = OptInBackup(optIn = optIn, enhanced4gMode = 0)

    @Test
    fun onlyShannonIsExpectedToWork() {
        assertEquals(PersistentVoLteSupport.EXPECTED, ImsStack.SHANNON.persistentVoLteSupport)
        assertEquals(PersistentVoLteSupport.UNSUPPORTED, ImsStack.AOSP_IMSSTACK.persistentVoLteSupport)
        assertEquals(PersistentVoLteSupport.UNKNOWN, ImsStack.UNKNOWN.persistentVoLteSupport)
    }

    @Test
    fun switchStaysWhereTheOptInMayWork() {
        for (support in listOf(PersistentVoLteSupport.EXPECTED, PersistentVoLteSupport.UNKNOWN)) {
            for (on in listOf(true, false)) {
                assertEquals(PersistentVoLteControl.SWITCH, persistentVoLteControl(support, on, canRestore = true))
            }
        }
    }

    @Test
    fun optInCannotBeTurnedOnWhereItHasNoEffect() {
        val support = PersistentVoLteSupport.UNSUPPORTED
        assertEquals(PersistentVoLteControl.NONE, persistentVoLteControl(support, optInEnabled = false, canRestore = false))
        assertEquals(PersistentVoLteControl.NONE, persistentVoLteControl(support, optInEnabled = false, canRestore = true))
    }

    @Test
    fun optInWithoutEffectCanBeUndoneByTheUser() {
        val support = PersistentVoLteSupport.UNSUPPORTED
        assertEquals(PersistentVoLteControl.RESTORE_ORIGINAL, persistentVoLteControl(support, optInEnabled = true, canRestore = true))
        assertEquals(PersistentVoLteControl.TURN_OFF, persistentVoLteControl(support, optInEnabled = true, canRestore = false))
    }

    @Test
    fun onlyAKnownOriginalValueIsRestored() {
        assertEquals(-1, optInToRestore(backup(-1)))
        assertEquals(0, optInToRestore(backup(0)))
        assertNull(optInToRestore(backup(1)))
        assertNull(optInToRestore(null))
    }

    @Test
    fun aSkippedWriteIsNotASuccess() {
        assertFalse(BrokerResult.UNSUPPORTED.ok)
        assertTrue(BrokerResult.UNSUPPORTED.unsupported)
        assertFalse(BrokerResult.OK.unsupported)
        assertFalse(BrokerResult(false, "x").unsupported)
    }
}
