package com.apkgallery.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoDismissGestureTest {
    @Test
    fun requiresDownwardVerticalMotionBeyondSlop() {
        assertTrue(shouldStartDismissGesture(totalX = 5f, totalY = 20f, touchSlop = 10f))
        assertFalse(shouldStartDismissGesture(totalX = 0f, totalY = 10f, touchSlop = 10f))
        assertFalse(shouldStartDismissGesture(totalX = 0f, totalY = -20f, touchSlop = 10f))
    }

    @Test
    fun preservesMostlyHorizontalMotion() {
        assertFalse(shouldStartDismissGesture(totalX = 20f, totalY = 12f, touchSlop = 10f))
    }
}
