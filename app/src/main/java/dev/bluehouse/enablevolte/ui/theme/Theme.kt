package dev.bluehouse.enablevolte.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat

private val MonochromeLightColorScheme =
    lightColorScheme(
        primary = MonoPrimaryLight,
        onPrimary = MonoOnPrimaryLight,
        primaryContainer = MonoPrimaryContainerLight,
        onPrimaryContainer = MonoOnPrimaryContainerLight,
        inversePrimary = MonoPrimaryDark,
        secondary = MonoSecondaryLight,
        onSecondary = MonoOnSecondaryLight,
        secondaryContainer = MonoSecondaryContainerLight,
        onSecondaryContainer = MonoOnSecondaryContainerLight,
        tertiary = MonoTertiaryLight,
        onTertiary = MonoOnTertiaryLight,
        tertiaryContainer = MonoTertiaryContainerLight,
        onTertiaryContainer = MonoOnTertiaryContainerLight,
        background = MonoBackgroundLight,
        onBackground = MonoOnBackgroundLight,
        surface = MonoBackgroundLight,
        onSurface = MonoOnBackgroundLight,
        surfaceVariant = MonoSurfaceVariantLight,
        onSurfaceVariant = MonoOnSurfaceVariantLight,
        surfaceTint = MonoPrimaryLight,
        inverseSurface = MonoInverseSurfaceLight,
        inverseOnSurface = MonoInverseOnSurfaceLight,
        outline = MonoOutlineLight,
        outlineVariant = MonoOutlineVariantLight,
        surfaceBright = MonoBackgroundLight,
        surfaceDim = MonoSurfaceDimLight,
        surfaceContainerLowest = MonoSurfaceContainerLowestLight,
        surfaceContainerLow = MonoSurfaceContainerLowLight,
        surfaceContainer = MonoSurfaceContainerLight,
        surfaceContainerHigh = MonoSurfaceContainerHighLight,
        surfaceContainerHighest = MonoSurfaceContainerHighestLight,
    )

private val MonochromeDarkColorScheme =
    darkColorScheme(
        primary = MonoPrimaryDark,
        onPrimary = MonoOnPrimaryDark,
        primaryContainer = MonoPrimaryContainerDark,
        onPrimaryContainer = MonoOnPrimaryContainerDark,
        inversePrimary = MonoPrimaryLight,
        secondary = MonoSecondaryDark,
        onSecondary = MonoOnSecondaryDark,
        secondaryContainer = MonoSecondaryContainerDark,
        onSecondaryContainer = MonoOnSecondaryContainerDark,
        tertiary = MonoTertiaryDark,
        onTertiary = MonoOnTertiaryDark,
        tertiaryContainer = MonoTertiaryContainerDark,
        onTertiaryContainer = MonoOnTertiaryContainerDark,
        background = MonoBackgroundDark,
        onBackground = MonoOnBackgroundDark,
        surface = MonoBackgroundDark,
        onSurface = MonoOnBackgroundDark,
        surfaceVariant = MonoSurfaceVariantDark,
        onSurfaceVariant = MonoOnSurfaceVariantDark,
        surfaceTint = MonoPrimaryDark,
        inverseSurface = MonoInverseSurfaceDark,
        inverseOnSurface = MonoInverseOnSurfaceDark,
        outline = MonoOutlineDark,
        outlineVariant = MonoOutlineVariantDark,
        surfaceBright = MonoSurfaceBrightDark,
        surfaceDim = MonoBackgroundDark,
        surfaceContainerLowest = MonoSurfaceContainerLowestDark,
        surfaceContainerLow = MonoSurfaceContainerLowDark,
        surfaceContainer = MonoSurfaceContainerDark,
        surfaceContainerHigh = MonoSurfaceContainerHighDark,
        surfaceContainerHighest = MonoSurfaceContainerHighestDark,
    )

/**
 * The app theme. [useSystemColors] is the user's choice ([dev.bluehouse.enablevolte.SettingsRepository.useSystemColors]);
 * it only takes effect on Android 12+, see [useDynamicColor].
 */
@Suppress("ktlint:standard:function-naming")
@Composable
fun EnableVoLTETheme(
    useSystemColors: Boolean,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme =
        if (useDynamicColor(useSystemColors, Build.VERSION.SDK_INT)) {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else if (darkTheme) {
            MonochromeDarkColorScheme
        } else {
            MonochromeLightColorScheme
        }
    val view = LocalView.current
    if (!view.isInEditMode) {
        // The window is edge to edge (targetSdk 36), so the top bar's primary color runs
        // under the status bar: pick icons that contrast with it. primary is dark in the
        // light theme and light in the dark one, in both palettes.
        SideEffect {
            ViewCompat.getWindowInsetsController(view)?.isAppearanceLightStatusBars = darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
