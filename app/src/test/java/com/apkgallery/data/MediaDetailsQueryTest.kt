package com.apkgallery.data

import android.provider.MediaStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression coverage for the Android 8 bug: the images view has no duration
 * column, so a photo query that asks for it fails and drops the basic fields.
 */
class MediaDetailsQueryTest {

    @Test
    fun photoProjectionNeverAsksForDuration() {
        val projection = MediaDetailsQuery.projection(isVideo = false)

        assertFalse(projection.contains(MediaStore.Video.Media.DURATION))
        assertTrue(projection.contains(MediaDetailsQuery.WIDTH_COLUMN))
        assertTrue(projection.contains(MediaDetailsQuery.HEIGHT_COLUMN))
        assertTrue(projection.contains(MediaDetailsQuery.DATE_TAKEN_COLUMN))
    }

    @Test
    fun videoProjectionAsksForDuration() {
        val projection = MediaDetailsQuery.projection(isVideo = true)

        assertTrue(projection.contains(MediaStore.Video.Media.DURATION))
    }

    @Test
    fun bothProjectionsIncludeTheBasicColumns() {
        val basics = arrayOf(
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.DATE_ADDED,
        )

        assertTrue(basics.all { it in MediaDetailsQuery.projection(isVideo = false) })
        assertTrue(basics.all { it in MediaDetailsQuery.projection(isVideo = true) })
        assertTrue(MediaDetailsQuery.basicsOnly.contentEquals(basics))
    }

    @Test
    fun basicsOnlyFallbackDropsEveryOptionalColumn() {
        val fallback = MediaDetailsQuery.basicsOnly

        assertFalse(fallback.contains(MediaDetailsQuery.WIDTH_COLUMN))
        assertFalse(fallback.contains(MediaDetailsQuery.HEIGHT_COLUMN))
        assertFalse(fallback.contains(MediaDetailsQuery.DATE_TAKEN_COLUMN))
        assertFalse(fallback.contains(MediaStore.Video.Media.DURATION))
    }

    @Test
    fun dateTakenColumnNameIsThePre29Name() {
        assertTrue(MediaDetailsQuery.DATE_TAKEN_COLUMN == "datetaken")
    }
}
