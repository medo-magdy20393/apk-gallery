package com.apkgallery.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class CopyToAlbumUseCaseTest {
    @Test
    fun `destination accepts primary volume metadata even when collection uri is merged`() {
        // MediaItem URIs may come from the merged external collection; copy
        // destination support is decided by the row's VOLUME_NAME metadata.
        assertEquals(
            "Pictures/Target/",
            CopyToAlbumUseCase.destinationRelativePath("external_primary", "Pictures/Target/"),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `destination rejects secondary volume metadata`() {
        CopyToAlbumUseCase.destinationRelativePath("ABCD-1234", "Pictures/Target/")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `destination rejects missing raw path instead of normalized cover fallback`() {
        CopyToAlbumUseCase.destinationRelativePath("external_primary", null)
    }

    @Test
    fun `copy keeps source display name and supplies kind-specific fallback`() {
        assertEquals("holiday.jpg", CopyToAlbumUseCase.displayName(" holiday.jpg ", false))
        assertEquals("photo.jpg", CopyToAlbumUseCase.displayName(null, false))
        assertEquals("video.mp4", CopyToAlbumUseCase.displayName("", true))
    }
}
