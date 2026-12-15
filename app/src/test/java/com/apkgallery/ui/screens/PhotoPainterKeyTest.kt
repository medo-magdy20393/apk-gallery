package com.apkgallery.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Regression for the key that recreates the viewer painter on a mode change. */
class PhotoPainterKeyTest {

    @Test
    fun `current and inactive modes force different painter keys`() {
        assertNotEquals(photoPainterKey(42L, true), photoPainterKey(42L, false))
    }

    @Test
    fun `key is stable within a mode and distinct per item`() {
        assertEquals(photoPainterKey(42L, true), photoPainterKey(42L, true))
        assertEquals(photoPainterKey(42L, false), photoPainterKey(42L, false))
        assertNotEquals(photoPainterKey(42L, true), photoPainterKey(43L, true))
    }
}
