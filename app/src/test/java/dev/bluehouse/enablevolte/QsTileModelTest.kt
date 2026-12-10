package dev.bluehouse.enablevolte

import android.service.quicksettings.Tile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QsTileModelTest {
    @Test
    fun settledOnAndOffHaveTheirOwnIcons() {
        assertEquals(QsTileView(Tile.STATE_ACTIVE, QsTileIcon.ON, QsTileText.ON), tileView(QsTileStatus.Settled(true)))
        assertEquals(QsTileView(Tile.STATE_INACTIVE, QsTileIcon.OFF, QsTileText.OFF), tileView(QsTileStatus.Settled(false)))
    }

    @Test
    fun unknownIsUnavailableWithItsOwnIcon() {
        assertEquals(
            QsTileView(Tile.STATE_UNAVAILABLE, QsTileIcon.UNKNOWN, QsTileText.UNKNOWN),
            tileView(QsTileStatus.Unknown),
        )
    }

    @Test
    fun applyingAlreadyShowsTheTarget() {
        assertEquals(QsTileView(Tile.STATE_ACTIVE, QsTileIcon.ON, QsTileText.APPLYING), tileView(QsTileStatus.Applying(true)))
        assertEquals(QsTileView(Tile.STATE_INACTIVE, QsTileIcon.OFF, QsTileText.APPLYING), tileView(QsTileStatus.Applying(false)))
    }

    @Test
    fun failedAndNeedsAppShowWhatTheSystemHas() {
        assertEquals(QsTileView(Tile.STATE_ACTIVE, QsTileIcon.ON, QsTileText.FAILED), tileView(QsTileStatus.Failed(true)))
        assertEquals(QsTileView(Tile.STATE_INACTIVE, QsTileIcon.OFF, QsTileText.OPEN_APP), tileView(QsTileStatus.NeedsApp(false)))
    }

    @Test
    fun restartingIsNotShownAsUnregistered() {
        assertEquals(QsTileView(Tile.STATE_INACTIVE, QsTileIcon.UNKNOWN, QsTileText.RESTARTING), tileView(QsTileStatus.Restarting))
    }

    @Test
    fun busyOnlyWhileTheWorkIsFresh() {
        assertFalse(stillBusy(null, now = 1_000, maxMs = 30_000))
        assertTrue(stillBusy(0, now = 29_999, maxMs = 30_000))
        assertFalse(stillBusy(0, now = 30_000, maxMs = 30_000))
        // Clock went back (reboot is not possible for elapsed time, but be safe).
        assertFalse(stillBusy(5_000, now = 1_000, maxMs = 30_000))
    }

    @Test
    fun savesOnlyForACardTheAppAlreadyManages() {
        assertEquals(TileSave.SAVE, tileSave(awaitsChoice = false, hasSavedSettings = true))
        assertEquals(TileSave.NOTHING_SAVED, tileSave(awaitsChoice = false, hasSavedSettings = false))
        assertEquals(TileSave.BLOCKED, tileSave(awaitsChoice = true, hasSavedSettings = true))
        assertEquals(TileSave.BLOCKED, tileSave(awaitsChoice = true, hasSavedSettings = false))
    }

    @Test
    fun writeThatTookSettles() {
        assertEquals(QsTileStatus.Settled(false), afterWrite(target = false, writeOk = true, readBack = false, before = true))
    }

    @Test
    fun writeThatFailedShowsWhatIsLeft() {
        assertEquals(QsTileStatus.Failed(true), afterWrite(target = false, writeOk = false, readBack = true, before = true))
        assertEquals(QsTileStatus.Failed(true), afterWrite(target = false, writeOk = false, readBack = null, before = true))
    }

    @Test
    fun writeThatDidNotTakeIsAFailure() {
        assertEquals(QsTileStatus.Failed(true), afterWrite(target = false, writeOk = true, readBack = true, before = true))
    }

    @Test
    fun unreadableAfterAGoodWriteIsUnknown() {
        assertEquals(QsTileStatus.Unknown, afterWrite(target = true, writeOk = true, readBack = null, before = false))
    }

    @Test
    fun restartEndsOnceImsCameBack() {
        assertEquals(QsTileStatus.Settled(true), afterRestartPoll(registered = true, msSinceReset = 1_000, sawUnregistered = true))
    }

    @Test
    fun oldRegistrationRightAfterTheResetDoesNotCount() {
        assertNull(afterRestartPoll(registered = true, msSinceReset = 1_000, sawUnregistered = false))
        assertEquals(
            QsTileStatus.Settled(true),
            afterRestartPoll(registered = true, msSinceReset = IMS_TILE_MIN_RESTART_MS, sawUnregistered = false),
        )
    }

    @Test
    fun restartKeepsWaitingWhileUnregistered() {
        assertNull(afterRestartPoll(registered = false, msSinceReset = IMS_TILE_RESTART_WAIT_MS - 1, sawUnregistered = true))
        assertNull(afterRestartPoll(registered = null, msSinceReset = 0, sawUnregistered = false))
    }

    @Test
    fun restartGivesUpAfterTheWait() {
        assertEquals(
            QsTileStatus.Settled(false),
            afterRestartPoll(registered = false, msSinceReset = IMS_TILE_RESTART_WAIT_MS, sawUnregistered = true),
        )
        assertEquals(
            QsTileStatus.Unknown,
            afterRestartPoll(registered = null, msSinceReset = IMS_TILE_RESTART_WAIT_MS, sawUnregistered = false),
        )
    }

    @Test
    fun imsTileWithoutRestartShowsWhatItReads() {
        assertEquals(QsTileStatus.Settled(true), imsTileStatus(true, null, false, now = 100))
        assertEquals(QsTileStatus.Unknown, imsTileStatus(null, null, false, now = 100))
    }

    @Test
    fun imsTileRestartingUntilBackOrTimeout() {
        assertEquals(QsTileStatus.Restarting, imsTileStatus(false, restartStartedAt = 0, sawUnregistered = true, now = 3_000))
        assertEquals(QsTileStatus.Settled(true), imsTileStatus(true, restartStartedAt = 0, sawUnregistered = true, now = 3_000))
    }

    @Test
    fun aRestartReadLongAfterwardsNeverSticks() {
        // The process was frozen for minutes: the first read ends the restart.
        assertEquals(
            QsTileStatus.Settled(false),
            imsTileStatus(false, restartStartedAt = 0, sawUnregistered = false, now = 600_000),
        )
    }
}
