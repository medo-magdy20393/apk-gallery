package com.apkgallery.domain

import com.apkgallery.data.FakeMediaSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumDerivationTest {

    @Test
    fun `folders with media become Albums with correct name count and cover`() = runTest {
        val source = FakeMediaSource()
        source.addItems(
            MediaItem(1, "uri1", "image/jpeg", 1000, "bucket1", "Camera", "", false),
            MediaItem(2, "uri2", "image/jpeg", 2000, "bucket1", "Camera", "", false),
            MediaItem(3, "uri3", "video/mp4", 3000, "bucket2", "Screenshots", "", true),
        )

        val mediaItems = source.getMediaItems()
        val albums = AlbumsUseCase.deriveAlbums(mediaItems)

        assertEquals(2, albums.size)

        val camera = albums.find { it.name == "Camera" }
        assertTrue(camera != null)
        assertEquals(2, camera!!.itemCount)
        assertEquals(2L, camera.cover.id)

        val screenshots = albums.find { it.name == "Screenshots" }
        assertTrue(screenshots != null)
        assertEquals(1, screenshots!!.itemCount)
        assertEquals(3L, screenshots.cover.id)
    }

    @Test
    fun `albums sorted by most recently updated`() = runTest {
        val source = FakeMediaSource()
        source.addItems(
            MediaItem(1, "uri1", "image/jpeg", 1000, "bucketA", "Old", "", false),
            MediaItem(2, "uri2", "image/jpeg", 3000, "bucketB", "Recent", "", false),
            MediaItem(3, "uri3", "image/jpeg", 2000, "bucketC", "Mid", "", false),
        )

        val mediaItems = source.getMediaItems()
        val albums = AlbumsUseCase.deriveAlbums(mediaItems)

        assertEquals(listOf("Recent", "Mid", "Old"), albums.map { it.name })
    }

    @Test
    fun `folder with no media items yields no Album`() = runTest {
        val source = FakeMediaSource()

        val mediaItems = source.getMediaItems()
        val albums = AlbumsUseCase.deriveAlbums(mediaItems)

        assertTrue(albums.isEmpty())
    }

    @Test
    fun `items excluded by nomedia do not form Albums`() = runTest {
        val source = FakeMediaSource()
        source.addItems(
            MediaItem(1, "uri1", "image/jpeg", 1000, "visible", "Visible", "", false),
            MediaItem(2, "uri2", "image/jpeg", 2000, "hidden", "Hidden", "", false),
        )
        source.addNoMediaFolder("hidden")

        val albums = AlbumsUseCase.deriveAlbums(source.getMediaItems())

        assertEquals(1, albums.size)
        assertEquals("Visible", albums[0].name)
    }

    @Test
    fun `cover is the most recently added item in the folder`() = runTest {
        val source = FakeMediaSource()
        source.addItems(
            MediaItem(10, "old", "image/jpeg", 100, "bucketX", "Test", "", false),
            MediaItem(20, "mid", "image/jpeg", 200, "bucketX", "Test", "", false),
            MediaItem(30, "new", "image/jpeg", 300, "bucketX", "Test", "", false),
        )

        val mediaItems = source.getMediaItems()
        val albums = AlbumsUseCase.deriveAlbums(mediaItems)

        assertEquals(1, albums.size)
        assertEquals(30L, albums[0].cover.id)
    }
}
