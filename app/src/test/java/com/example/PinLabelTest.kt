package com.example

import com.example.ui.screens.WorldMapViewportCamera
import org.junit.Assert.assertEquals
import org.junit.Test

class PinLabelTest {
    @Test
    fun shortNamesNeverCutABracketInHalf() {
        assertEquals("Murkfen Hollow (-29)", WorldMapViewportCamera.shortPinName("Murkfen Hollow (-29)"))
        assertEquals("Sunken Cathedral Crypt", WorldMapViewportCamera.shortPinName("Sunken Cathedral Crypt (-31)"))
        assertEquals("Frostpeak Glacial Citadel".take(21).trimEnd() + "…", WorldMapViewportCamera.shortPinName("Frostpeak Glacial Citadel"))
    }
}
