package com.example.faceblur.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurEffectSelectionTest {
    @Test fun gaussianIsTheOnlyActiveEffectWhenSelected() {
        val state = BlurEffectSelection("GAUSSIAN")
        assertTrue(state.gaussian)
        assertEquals(1, state.activeEffectCount)
    }

    @Test fun mosaicIsTheOnlyActiveEffectWhenSelected() {
        val state = BlurEffectSelection("MOSAIC")
        assertTrue(state.mosaic)
        assertEquals(1, state.activeEffectCount)
    }

    @Test fun colourIsTheOnlyActiveEffectWhenSelected() {
        val state = BlurEffectSelection("COLOR_TINT")
        assertTrue(state.colour)
        assertEquals(1, state.activeEffectCount)
    }
}
