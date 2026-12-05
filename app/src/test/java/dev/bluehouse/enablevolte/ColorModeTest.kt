package dev.bluehouse.enablevolte

import dev.bluehouse.enablevolte.ui.theme.supportsDynamicColor
import dev.bluehouse.enablevolte.ui.theme.useDynamicColor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorModeTest {
    @Test
    fun systemColorsOnAndroid12AndLater() {
        assertTrue(useDynamicColor(useSystemColors = true, sdkInt = 31))
        assertTrue(useDynamicColor(useSystemColors = true, sdkInt = 36))
    }

    @Test
    fun appPaletteWhenTurnedOff() {
        assertFalse(useDynamicColor(useSystemColors = false, sdkInt = 31))
        assertFalse(useDynamicColor(useSystemColors = false, sdkInt = 36))
    }

    @Test
    fun appPaletteBelowAndroid12WhateverTheSetting() {
        assertFalse(useDynamicColor(useSystemColors = true, sdkInt = 30))
        assertFalse(useDynamicColor(useSystemColors = true, sdkInt = 28))
        assertFalse(useDynamicColor(useSystemColors = false, sdkInt = 30))
    }

    @Test
    fun settingIsOfferedOnlyWhereItDoesSomething() {
        assertFalse(supportsDynamicColor(30))
        assertTrue(supportsDynamicColor(31))
    }
}
