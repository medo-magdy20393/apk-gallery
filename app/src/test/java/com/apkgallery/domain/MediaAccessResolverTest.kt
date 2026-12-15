package com.apkgallery.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaAccessResolverTest {
    @Test
    fun `legacy storage permission grants full access below Android 13`() {
        assertEquals(MediaAccess.None, MediaAccessResolver.resolve(32, hasLegacyStorage = false))
        assertEquals(MediaAccess.Full, MediaAccessResolver.resolve(32, hasLegacyStorage = true))
        assertEquals(MediaAccess.None, MediaAccessResolver.resolve(32, hasImages = true, hasVideos = true))
    }

    @Test
    fun `Android 13 requires both collections for full access`() {
        assertEquals(MediaAccess.None, MediaAccessResolver.resolve(33))
        assertEquals(MediaAccess.PhotosOnly, MediaAccessResolver.resolve(33, hasImages = true))
        assertEquals(MediaAccess.None, MediaAccessResolver.resolve(33, hasVideos = true))
        assertEquals(MediaAccess.Full, MediaAccessResolver.resolve(33, hasImages = true, hasVideos = true))
        assertEquals(MediaAccess.None, MediaAccessResolver.resolve(33, hasSelectedPhotos = true))
    }

    @Test
    fun `Android 14 selected access and grant precedence`() {
        assertEquals(MediaAccess.None, MediaAccessResolver.resolve(34))
        assertEquals(MediaAccess.SelectedPhotos, MediaAccessResolver.resolve(34, hasSelectedPhotos = true))
        assertEquals(MediaAccess.PhotosOnly, MediaAccessResolver.resolve(34, hasImages = true))
        assertEquals(MediaAccess.SelectedPhotos, MediaAccessResolver.resolve(34, hasVideos = true, hasSelectedPhotos = true))
        assertEquals(MediaAccess.Full, MediaAccessResolver.resolve(34, hasImages = true, hasVideos = true))
        assertEquals(MediaAccess.Full, MediaAccessResolver.resolve(34, hasImages = true, hasVideos = true, hasSelectedPhotos = true))
    }

    @Test
    fun `purging requires full access and no locked folders`() {
        MediaAccess.entries.forEach { access ->
            assertEquals(access == MediaAccess.Full,
                StaleFavouritePolicy.shouldPurge(access, emptySet()))
        }
        assertEquals(false, StaleFavouritePolicy.shouldPurge(MediaAccess.Full, setOf("locked")))
    }

    @Test
    fun `Android 14 compatibility grants are not trusted without runtime opt in even if auto declared`() {
        val compatibilityAccess = MediaAccessResolver.resolve(
            sdkInt = 34,
            hasImages = true,
            hasVideos = true,
        )
        assertEquals(MediaAccess.Full, compatibilityAccess)
        assertEquals(
            MediaAccess.SelectedPhotos,
            MediaAccessTrustPolicy.forStaleFavouritePurge(34, compatibilityAccess, requestsSelectedPhotosOptIn = false),
        )
        assertEquals(
            false,
            StaleFavouritePolicy.shouldPurge(
                MediaAccessTrustPolicy.forStaleFavouritePurge(34, compatibilityAccess, requestsSelectedPhotosOptIn = false),
                emptySet(),
            ),
        )
    }

    @Test
    fun `runtime opt in preserves resolver full precedence and pre Android 14 behavior`() {
        assertEquals(
            MediaAccess.Full,
            MediaAccessTrustPolicy.forStaleFavouritePurge(34, MediaAccess.Full, requestsSelectedPhotosOptIn = true),
        )
        assertEquals(
            MediaAccess.Full,
            MediaAccessTrustPolicy.forStaleFavouritePurge(33, MediaAccess.Full, requestsSelectedPhotosOptIn = false),
        )
        assertEquals(
            MediaAccess.SelectedPhotos,
            MediaAccessTrustPolicy.forStaleFavouritePurge(34, MediaAccess.SelectedPhotos, requestsSelectedPhotosOptIn = false),
        )
    }
}
