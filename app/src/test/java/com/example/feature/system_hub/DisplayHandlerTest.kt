package com.example.feature.system_hub

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayHandlerTest {
    @Test
    fun brightnessToggleMovesHighValuesToTenPercent() {
        assertEquals(DisplayHandler.BRIGHTNESS_LOW_LEVEL, DisplayHandler.nextBrightnessLevel(255))
        assertEquals(DisplayHandler.BRIGHTNESS_LOW_LEVEL, DisplayHandler.nextBrightnessLevel(120))
        assertEquals(DisplayHandler.BRIGHTNESS_LOW_LEVEL, DisplayHandler.nextBrightnessLevel(27))
    }

    @Test
    fun brightnessToggleMovesTenPercentOrLowerToFull() {
        assertEquals(DisplayHandler.BRIGHTNESS_FULL_LEVEL, DisplayHandler.nextBrightnessLevel(26))
        assertEquals(DisplayHandler.BRIGHTNESS_FULL_LEVEL, DisplayHandler.nextBrightnessLevel(10))
        assertEquals(DisplayHandler.BRIGHTNESS_FULL_LEVEL, DisplayHandler.nextBrightnessLevel(0))
    }

    @Test
    fun brightnessToggleClampsOutOfRangeValuesBeforeChoosingMode() {
        assertEquals(DisplayHandler.BRIGHTNESS_FULL_LEVEL, DisplayHandler.nextBrightnessLevel(-20))
        assertEquals(DisplayHandler.BRIGHTNESS_LOW_LEVEL, DisplayHandler.nextBrightnessLevel(300))
    }
}
