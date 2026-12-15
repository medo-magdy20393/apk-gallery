package com.apkgallery.domain

import com.apkgallery.data.FakeFavouritesSource
import com.apkgallery.data.FakeIgnoredFoldersSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IgnoredFoldersTest {

    private val cameraItem = MediaItem(1L, "u1", "image/jpeg", 1000, "bucket_camera", "Camera", "", false)
    private val screenshotsItem = MediaItem(2L, "u2", "image/jpeg", 2000, "bucket_ss", "Screenshots", "", false)
    private val downloadsItem = MediaItem(3L, "u3", "image/jpeg", 3000, "bucket_dl", "Downloads", "", false)

    @Test
    fun `ignored bucket excluded from derived albums`() = runTest {
        val ignoredSource = FakeIgnoredFoldersSource()
        ignoredSource.ignore("bucket_camera")

        val items = listOf(cameraItem, screenshotsItem, downloadsItem)
        val ignoredBucketIds = ignoredSource.observeIgnoredBucketIds().first()

        val filteredItems = items.filter { it.bucketId !in ignoredBucketIds }
        val albums = AlbumsUseCase.deriveAlbums(filteredItems)

        assertEquals(2, albums.size)
        assertTrue(albums.none { it.bucketId == "bucket_camera" })
        assertTrue(albums.any { it.bucketId == "bucket_ss" })
        assertTrue(albums.any { it.bucketId == "bucket_dl" })
    }

    @Test
    fun `non-ignored buckets preserved in derived albums`() = runTest {
        val ignoredSource = FakeIgnoredFoldersSource()
        ignoredSource.ignore("bucket_camera")

        val items = listOf(cameraItem, screenshotsItem, downloadsItem)
        val ignoredBucketIds = ignoredSource.observeIgnoredBucketIds().first()

        val filteredItems = items.filter { it.bucketId !in ignoredBucketIds }
        val albums = AlbumsUseCase.deriveAlbums(filteredItems)

        assertEquals(2, albums.size)
        assertTrue(albums.any { it.name == "Screenshots" })
        assertTrue(albums.any { it.name == "Downloads" })
    }

    @Test
    fun `items from ignored bucket excluded from FavouritesSection`() = runTest {
        val favouritesSource = FakeFavouritesSource()
        val ignoredSource = FakeIgnoredFoldersSource()

        favouritesSource.toggle(FavouriteKey(1L, false))
        favouritesSource.toggle(FavouriteKey(2L, false))
        ignoredSource.ignore("bucket_camera")

        val items = listOf(cameraItem, screenshotsItem)
        val ignoredBucketIds = ignoredSource.observeIgnoredBucketIds().first()
        val favourites = favouritesSource.observeFavourites().first()

        val filteredItems = items.filter { it.bucketId !in ignoredBucketIds }
        val result = FavouritesSectionUseCase.compute(filteredItems, favourites)

        assertEquals(1, result.favouritedItems.size)
        assertEquals(2L, result.favouritedItems.first().id)
    }

    @Test
    fun `unignoring restores album and its items`() = runTest {
        val ignoredSource = FakeIgnoredFoldersSource()

        ignoredSource.ignore("bucket_camera")
        var ignoredBucketIds = ignoredSource.observeIgnoredBucketIds().first()
        assertEquals(setOf("bucket_camera"), ignoredBucketIds)

        var items = listOf(cameraItem, screenshotsItem)
        var filteredItems = items.filter { it.bucketId !in ignoredBucketIds }
        var albums = AlbumsUseCase.deriveAlbums(filteredItems)
        assertEquals(1, albums.size)
        assertTrue(albums.none { it.bucketId == "bucket_camera" })

        ignoredSource.unignore("bucket_camera")
        ignoredBucketIds = ignoredSource.observeIgnoredBucketIds().first()
        assertTrue(ignoredBucketIds.isEmpty())

        filteredItems = items.filter { it.bucketId !in ignoredBucketIds }
        albums = AlbumsUseCase.deriveAlbums(filteredItems)
        assertEquals(2, albums.size)
        assertTrue(albums.any { it.bucketId == "bucket_camera" })
    }

    @Test
    fun `unignoring restores items in FavouritesSection`() = runTest {
        val favouritesSource = FakeFavouritesSource()
        val ignoredSource = FakeIgnoredFoldersSource()

        favouritesSource.toggle(FavouriteKey(1L, false))
        favouritesSource.toggle(FavouriteKey(2L, false))
        ignoredSource.ignore("bucket_camera")

        val items = listOf(cameraItem, screenshotsItem)
        var ignoredBucketIds = ignoredSource.observeIgnoredBucketIds().first()
        var favourites = favouritesSource.observeFavourites().first()
        var filteredItems = items.filter { it.bucketId !in ignoredBucketIds }
        var result = FavouritesSectionUseCase.compute(filteredItems, favourites)
        assertEquals(1, result.favouritedItems.size)

        ignoredSource.unignore("bucket_camera")
        ignoredBucketIds = ignoredSource.observeIgnoredBucketIds().first()
        favourites = favouritesSource.observeFavourites().first()
        filteredItems = items.filter { it.bucketId !in ignoredBucketIds }
        result = FavouritesSectionUseCase.compute(filteredItems, favourites)
        assertEquals(2, result.favouritedItems.size)
    }

    @Test
    fun `empty ignored set preserves all albums`() = runTest {
        val ignoredSource = FakeIgnoredFoldersSource()

        val items = listOf(cameraItem, screenshotsItem)
        val ignoredBucketIds = ignoredSource.observeIgnoredBucketIds().first()

        val filteredItems = items.filter { it.bucketId !in ignoredBucketIds }
        val albums = AlbumsUseCase.deriveAlbums(filteredItems)

        assertEquals(2, albums.size)
    }

    @Test
    fun `multiple ignored buckets excluded simultaneously`() = runTest {
        val ignoredSource = FakeIgnoredFoldersSource()
        ignoredSource.ignore("bucket_camera")
        ignoredSource.ignore("bucket_ss")

        val items = listOf(cameraItem, screenshotsItem, downloadsItem)
        val ignoredBucketIds = ignoredSource.observeIgnoredBucketIds().first()

        val filteredItems = items.filter { it.bucketId !in ignoredBucketIds }
        val albums = AlbumsUseCase.deriveAlbums(filteredItems)

        assertEquals(1, albums.size)
        assertEquals("bucket_dl", albums.first().bucketId)
    }
}
