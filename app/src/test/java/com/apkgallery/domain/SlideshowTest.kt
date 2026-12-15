package com.apkgallery.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SlideshowTest {
    private fun item(video: Boolean) = MediaItem(0, "", "", 0, "", "", "", video)

    @Test fun skipsVideosToNextPhoto() {
        assertEquals(3, nextSlideshowPhotoIndex(listOf(item(false), item(true), item(true), item(false)), 0))
    }

    @Test fun returnsNullWhenNoPhotosRemain() {
        assertNull(nextSlideshowPhotoIndex(listOf(item(false), item(true)), 0))
    }

    @Test fun rejectsInvalidCurrentIndex() {
        assertNull(nextSlideshowPhotoIndex(listOf(item(false)), -1))
        assertNull(nextSlideshowPhotoIndex(emptyList(), 0))
    }
}
