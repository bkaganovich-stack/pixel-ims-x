package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupCallingStatusTest {
    private fun status(
        crossSimConfig: Boolean = true,
        userFlag: Boolean? = true,
        autoDataSwitch: Boolean? = true,
        systemTiesThem: Boolean? = true,
        activeSimCount: Int = 2,
    ) = backupCallingStatus(crossSimConfig, userFlag, autoDataSwitch, systemTiesThem, activeSimCount)

    @Test
    fun switchOnKeepsTheFlag() {
        assertEquals(BackupCallingStatus.OK, status())
        // The settings will turn the flag on by themselves.
        assertEquals(BackupCallingStatus.OK, status(userFlag = false))
    }

    @Test
    fun switchOffResetsTheFlagWhateverItIsNow() {
        assertEquals(BackupCallingStatus.WILL_BE_RESET, status(autoDataSwitch = false))
        assertEquals(BackupCallingStatus.WILL_BE_RESET, status(autoDataSwitch = false, userFlag = false))
        assertEquals(BackupCallingStatus.WILL_BE_RESET, status(autoDataSwitch = false, userFlag = null))
    }

    @Test
    fun nothingToSayWithoutBackupCallingOrASecondSim() {
        assertEquals(BackupCallingStatus.NOT_APPLICABLE, status(crossSimConfig = false, autoDataSwitch = false))
        assertEquals(BackupCallingStatus.NOT_APPLICABLE, status(activeSimCount = 1, autoDataSwitch = false))
        assertEquals(BackupCallingStatus.NOT_APPLICABLE, status(activeSimCount = 0, autoDataSwitch = null))
    }

    @Test
    fun nothingToSayWhereTheSystemDoesNotTieThem() {
        assertEquals(BackupCallingStatus.NOT_APPLICABLE, status(systemTiesThem = false, autoDataSwitch = false))
    }

    @Test
    fun unreadableIsUnknownNotAWarning() {
        assertEquals(BackupCallingStatus.UNKNOWN, status(autoDataSwitch = null))
        assertEquals(BackupCallingStatus.UNKNOWN, status(systemTiesThem = null, autoDataSwitch = false))
        assertEquals(BackupCallingStatus.UNKNOWN, status(userFlag = null))
    }

    @Test
    fun theDataSimsOwnPolicyDoesNotCount() {
        assertEquals(false, combineAutoDataSwitch(mapOf(1 to true, 2 to false), dataSubId = 1))
        assertEquals(true, combineAutoDataSwitch(mapOf(1 to false, 2 to true), dataSubId = 1))
    }

    @Test
    fun oneReadableYesIsEnough() {
        assertEquals(true, combineAutoDataSwitch(mapOf(1 to null, 2 to true, 3 to null), dataSubId = 1))
        assertNull(combineAutoDataSwitch(mapOf(1 to false, 2 to null), dataSubId = 1))
        assertEquals(false, combineAutoDataSwitch(mapOf(1 to null), dataSubId = 1))
    }
}
