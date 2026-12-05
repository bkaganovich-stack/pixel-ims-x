package dev.bluehouse.enablevolte.ui.theme

/** First Android version with dynamic (wallpaper) colors: 12, API 31. */
const val DYNAMIC_COLOR_MIN_SDK = 31

/** Whether the system color setting can be offered at all on [sdkInt]. */
fun supportsDynamicColor(sdkInt: Int): Boolean = sdkInt >= DYNAMIC_COLOR_MIN_SDK

/**
 * Whether the theme uses the system's dynamic colors: only when the user wants them and the
 * system has them. Below Android 12 the app's monochrome palette is used either way.
 */
fun useDynamicColor(
    useSystemColors: Boolean,
    sdkInt: Int,
): Boolean = useSystemColors && supportsDynamicColor(sdkInt)
