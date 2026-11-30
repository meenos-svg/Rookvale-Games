package com.example

import com.example.game.model.DisplaySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameRateCapTest {
    @Test
    fun defaultsTo60AndOffersBatteryAndMax() {
        assertEquals(60, DisplaySettings().fpsCap)
        assertTrue(DisplaySettings.FPS_CAPS.containsAll(listOf(30, 60, 0)))
    }
}
