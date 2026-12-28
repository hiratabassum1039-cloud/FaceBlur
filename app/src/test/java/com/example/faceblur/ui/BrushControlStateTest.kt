package com.example.faceblur.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class BrushControlStateTest {
    @Test fun plusIncreasesTheSharedValueAndActivatesPlus() {
        val state = BrushControlState(size = 30).adjust(BrushDirection.INCREASE)
        assertEquals(40, state.size)
        assertEquals(BrushDirection.INCREASE, state.activeDirection)
    }

    @Test fun minusDecreasesTheSharedValueAndActivatesMinus() {
        val state = BrushControlState(size = 30).adjust(BrushDirection.DECREASE)
        assertEquals(20, state.size)
        assertEquals(BrushDirection.DECREASE, state.activeDirection)
    }

    @Test fun sliderUsesTheSameValueAndUpdatesDirection() {
        val increased = BrushControlState(size = 30).moveSlider(55)
        val decreased = increased.moveSlider(20)
        assertEquals(55, increased.size)
        assertEquals(BrushDirection.INCREASE, increased.activeDirection)
        assertEquals(20, decreased.size)
        assertEquals(BrushDirection.DECREASE, decreased.activeDirection)
    }

    @Test fun adjustmentAndSliderClampAtBothLimits() {
        val minimum = BrushControlState(size = 5).adjust(BrushDirection.DECREASE)
        val maximum = BrushControlState(size = 100).adjust(BrushDirection.INCREASE)
        assertEquals(5, minimum.size)
        assertEquals(100, maximum.size)
        assertEquals(5, minimum.moveSlider(-100).size)
        assertEquals(100, maximum.moveSlider(500).size)
    }
}
