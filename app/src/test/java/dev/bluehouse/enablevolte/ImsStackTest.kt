package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Test

class ImsStackTest {
    @Test
    fun shannonPackageMeansShannon() {
        val stack =
            detectImsStack(
                packageExists = { it == SHANNON_IMS_PACKAGE || it == AOSP_IMSSTACK_PACKAGE },
                fileExists = { false },
            )
        assertEquals(ImsStack.SHANNON, stack)
    }

    @Test
    fun shannonApkWithoutPackageMeansShannon() {
        val stack =
            detectImsStack(
                packageExists = { false },
                fileExists = { it == "/product/priv-app/ShannonIms/ShannonIms.apk" },
            )
        assertEquals(ImsStack.SHANNON, stack)
    }

    @Test
    fun imsStackPackageOnlyMeansAosp() {
        val stack =
            detectImsStack(
                packageExists = { it == AOSP_IMSSTACK_PACKAGE },
                fileExists = { false },
            )
        assertEquals(ImsStack.AOSP_IMSSTACK, stack)
    }

    @Test
    fun nothingFoundMeansUnknown() {
        assertEquals(ImsStack.UNKNOWN, detectImsStack(packageExists = { false }, fileExists = { false }))
    }
}
