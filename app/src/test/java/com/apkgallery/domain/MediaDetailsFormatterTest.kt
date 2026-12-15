package com.apkgallery.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Behaviour of the read-only Info sheet's rows, without any Android APIs. */
class MediaDetailsFormatterTest {

    private fun formatDateForTest(epochMillis: Long) = "DATE($epochMillis)"

    @Test
    fun coreFactsAppearInSpecOrderAndAreFormatted() {
        val details = MediaDetails(
            name = "  IMG_0001.JPG  ",
            album = "Camera",
            path = "/storage/emulated/0/DCIM/Camera/IMG_0001.JPG",
            sizeBytes = 2L * 1024 * 1024,
            width = 4032,
            height = 3024,
            dateAdded = 10_000L,
        )

        assertEquals(
            listOf(
                MediaDetailRow("Name", "IMG_0001.JPG"),
                MediaDetailRow("Album", "Camera"),
                MediaDetailRow("Location", "/storage/emulated/0/DCIM/Camera/IMG_0001.JPG"),
                MediaDetailRow("Size", "2.0 MB"),
                MediaDetailRow("Dimensions", "4032 × 3024"),
                MediaDetailRow("Date added", "DATE(10000)"),
            ),
            MediaDetailsFormatter.rows(details, this::formatDateForTest),
        )
    }

    @Test
    fun optionalFactsAppearOnlyWherePresent() {
        val details = MediaDetails(
            dateTaken = 20_000L,
            camera = "Google Pixel 8",
            latitude = 37.7749,
            longitude = -122.4194,
            durationMs = 65_200L,
        )

        assertEquals(
            listOf(
                MediaDetailRow("Date taken", "DATE(20000)"),
                MediaDetailRow("Camera", "Google Pixel 8"),
                MediaDetailRow("Coordinates", "37.77490, -122.41940"),
                MediaDetailRow("Duration", "1:05"),
            ),
            MediaDetailsFormatter.rows(details, this::formatDateForTest),
        )
    }

    @Test
    fun blankUnknownAndZeroFactsAreOmittedEntirely() {
        val details = MediaDetails(
            name = "   ",
            album = "",
            path = "\t",
            sizeBytes = -1L,
            width = 0,
            height = 0,
            dateAdded = 0L,
            dateTaken = 0L,
            camera = "  ",
            durationMs = 0L,
        )

        assertTrue(MediaDetailsFormatter.rows(details, this::formatDateForTest).isEmpty())
    }

    @Test
    fun coordinatesNeedBothValues() {
        val onlyLatitude = MediaDetails(latitude = 10.0)
        assertTrue(MediaDetailsFormatter.rows(onlyLatitude, this::formatDateForTest).isEmpty())

        val both = MediaDetails(latitude = 10.0, longitude = 20.0)
        assertEquals(
            listOf(MediaDetailRow("Coordinates", "10.00000, 20.00000")),
            MediaDetailsFormatter.rows(both, this::formatDateForTest),
        )
    }

    @Test
    fun sizeFormattingUsesReadableUnits() {
        assertEquals("0 B", MediaDetailsFormatter.formatSize(0L))
        assertEquals("512 B", MediaDetailsFormatter.formatSize(512L))
        assertEquals("1.0 KB", MediaDetailsFormatter.formatSize(1024L))
        assertEquals("1.5 MB", MediaDetailsFormatter.formatSize(1536L * 1024L))
        assertEquals("2.0 GB", MediaDetailsFormatter.formatSize(2L * 1024L * 1024L * 1024L))
    }

    @Test
    fun durationFormattingHandlesMinutesAndHours() {
        assertEquals("0:42", MediaDetailsFormatter.formatDuration(42_000L))
        assertEquals("1:05", MediaDetailsFormatter.formatDuration(65_200L))
        assertEquals("1:02:03", MediaDetailsFormatter.formatDuration(3_723_000L))
    }
}
