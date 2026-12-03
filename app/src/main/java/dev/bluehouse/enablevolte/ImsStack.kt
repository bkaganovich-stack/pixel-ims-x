package dev.bluehouse.enablevolte

import android.content.Context
import android.content.pm.PackageManager
import java.io.File

/**
 * Which IMS implementation the phone runs.
 *
 * Pixel 6–10 (Tensor with a Samsung modem) use Shannon IMS; Pixel 11 (MediaTek modem) uses
 * AOSP ImsStack. Some carrier config keys are read only by one of them, so features that
 * work on one stack only are shown or hidden by this value.
 *
 * Rule for callers: [UNKNOWN] counts as "not Shannon". A Shannon-only feature is not shown
 * when the stack is [UNKNOWN].
 */
enum class ImsStack {
    SHANNON,
    AOSP_IMSSTACK,
    UNKNOWN,
}

/** Shannon IMS service package (Pixel 6–10). */
const val SHANNON_IMS_PACKAGE = "com.shannon.imsservice"

/**
 * AOSP ImsStack package (Pixel 11, MediaTek). Taken from pixel-ims-apn-tuner, not yet
 * confirmed on a device: check `adb shell pm list packages | grep -i ims` on a Pixel 11.
 */
const val AOSP_IMSSTACK_PACKAGE = "com.android.imsstack"

/** Where the Shannon IMS APK lives when the package itself is hidden from us. */
val SHANNON_IMS_APK_PATHS =
    listOf(
        "/system_ext/priv-app/ShannonIms/ShannonIms.apk",
        "/system/priv-app/ShannonIms/ShannonIms.apk",
        "/product/priv-app/ShannonIms/ShannonIms.apk",
    )

/** Pure detection logic; [ImsStackDetector] supplies the real package and file lookups. */
fun detectImsStack(
    packageExists: (String) -> Boolean,
    fileExists: (String) -> Boolean,
): ImsStack =
    when {
        packageExists(SHANNON_IMS_PACKAGE) -> ImsStack.SHANNON
        SHANNON_IMS_APK_PATHS.any(fileExists) -> ImsStack.SHANNON
        packageExists(AOSP_IMSSTACK_PACKAGE) -> ImsStack.AOSP_IMSSTACK
        else -> ImsStack.UNKNOWN
    }

/** Detects the IMS stack once per process. The answer cannot change without a reboot. */
object ImsStackDetector {
    @Volatile
    private var cached: ImsStack? = null

    fun get(context: Context): ImsStack =
        cached ?: detect(context.applicationContext).also { cached = it }

    private fun detect(context: Context): ImsStack {
        val pm = context.packageManager
        return detectImsStack(
            packageExists = { name ->
                try {
                    pm.getPackageInfo(name, 0)
                    true
                } catch (e: PackageManager.NameNotFoundException) {
                    false
                } catch (e: RuntimeException) {
                    false
                }
            },
            fileExists = { path ->
                try {
                    File(path).exists()
                } catch (e: SecurityException) {
                    false
                }
            },
        )
    }
}
