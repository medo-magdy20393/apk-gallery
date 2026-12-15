package com.apkgallery.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaPathsTest {

    @Test
    fun `relative path is normalized with trailing slash`() {
        assertEquals("DCIM/Camera/", MediaPaths.deriveRelativeDirectory("DCIM/Camera/"))
        assertEquals("DCIM/Camera/", MediaPaths.deriveRelativeDirectory("DCIM/Camera"))
    }

    @Test
    fun `absolute path uses volume-relative directory`() {
        assertEquals(
            "DCIM/Camera/",
            MediaPaths.deriveRelativeDirectory("/storage/emulated/0/DCIM/Camera/IMG_001.jpg"),
        )
    }

    @Test
    fun `absolute path without volume marker falls back to last two segments`() {
        assertEquals(
            "Custom/Photos/",
            MediaPaths.deriveRelativeDirectory("/mnt/sdcard/Custom/Photos/img.jpg"),
        )
    }

    @Test
    fun `empty path falls back to DCIM`() {
        assertEquals("DCIM/", MediaPaths.deriveRelativeDirectory(""))
    }
}
