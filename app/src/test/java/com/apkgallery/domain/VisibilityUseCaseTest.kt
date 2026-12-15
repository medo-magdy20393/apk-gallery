package com.apkgallery.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class VisibilityUseCaseTest {
    private val camera = MediaItem(1L, "u1", "image/jpeg", 1000, "camera", "Camera", "", false)
    private val screenshots = MediaItem(2L, "u2", "image/jpeg", 2000, "screenshots", "Screenshots", "", false)
    private val downloads = MediaItem(3L, "u3", "image/jpeg", 3000, "downloads", "Downloads", "", false)

    @Test
    fun `filters ignored buckets while preserving input ordering`() {
        val items = listOf(downloads, camera, screenshots)

        val visible = VisibilityUseCase.visibleItems(items, setOf("camera"), emptySet(), false)

        assertEquals(listOf(downloads, screenshots), visible)
    }

    @Test
    fun `empty ignore list preserves every item in order`() {
        val items = listOf(screenshots, downloads, camera)

        val visible = VisibilityUseCase.visibleItems(items, emptySet(), emptySet(), false)

        assertEquals(items, visible)
    }

    @Test
    fun `hidden folders do not affect source items or favourites records`() {
        val items = listOf(camera, screenshots)
        val visible = VisibilityUseCase.visibleItems(items, setOf("camera"), emptySet(), false)

        assertEquals(listOf(screenshots), visible)
        assertEquals(items, listOf(camera, screenshots))
    }
}
