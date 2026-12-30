package dev.bluehouse.enablevolte

import androidx.work.ExistingWorkPolicy
import androidx.work.WorkInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoApplyReadyPolicyTest {
    @Test
    fun aRunWaitingOutItsBackoffIsReplaced() {
        assertEquals(ExistingWorkPolicy.REPLACE, AutoApplyWorker.readyPolicy(listOf(WorkInfo.State.ENQUEUED)))
    }

    @Test
    fun aRunInProgressIsLeftAlone() {
        assertEquals(ExistingWorkPolicy.KEEP, AutoApplyWorker.readyPolicy(listOf(WorkInfo.State.RUNNING)))
    }

    @Test
    fun finishedOrNoWorkStartsANewRun() {
        assertEquals(ExistingWorkPolicy.REPLACE, AutoApplyWorker.readyPolicy(emptyList()))
        assertEquals(ExistingWorkPolicy.REPLACE, AutoApplyWorker.readyPolicy(listOf(WorkInfo.State.SUCCEEDED)))
    }
}
