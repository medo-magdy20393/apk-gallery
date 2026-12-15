package com.apkgallery.ui.components

import androidx.compose.ui.input.pointer.PointerId
import org.junit.Assert.assertEquals
import org.junit.Test

class GridColumnPinchTest {
    @Test
    fun pointerSetChangesRequirePinchRebaseline() {
        val twoFingers = setOf(PointerId(1L), PointerId(2L))

        assertEquals(false, samePointerMembership(twoFingers + PointerId(3L), twoFingers))
        assertEquals(false, samePointerMembership(setOf(PointerId(1L)), twoFingers))
        assertEquals(true, samePointerMembership(twoFingers, twoFingers))
    }

    @Test
    fun smallZoomJitterDoesNotChangeColumnsUntilThreshold() {
        val pinch = GridColumnPinch(threshold = 1.2f)

        assertEquals(3, pinch.onZoom(1.08f, 3))
        assertEquals(3, pinch.onZoom(1.08f, 3))
        assertEquals(2, pinch.onZoom(1.08f, 3))
    }

    @Test
    fun spreadRemovesColumnsAndCanCrossMultipleThresholds() {
        val pinch = GridColumnPinch(threshold = 1.2f)

        assertEquals(2, pinch.onZoom(1.5f, 4))
    }

    @Test
    fun pinchAddsColumnsAndStopsAtSupportedBounds() {
        val pinch = GridColumnPinch(threshold = 1.2f)

        assertEquals(6, pinch.onZoom(0.5f, 5))
        assertEquals(6, pinch.onZoom(0.5f, 6))
    }

    @Test
    fun resetClearsResidualZoomBetweenGestures() {
        val pinch = GridColumnPinch(threshold = 1.2f)

        assertEquals(3, pinch.onZoom(1.1f, 3))
        pinch.reset()
        assertEquals(3, pinch.onZoom(1.1f, 3))
    }
}
