package com.apkgallery.data

import com.apkgallery.domain.Favourite
import com.apkgallery.domain.FavouriteKey
import com.apkgallery.domain.MediaItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FavouritesSourceTest {

    @Test
    fun `toggle flips state from not favourite to favourite`() = runTest {
        val source = FakeFavouritesSource()
        val key = FavouriteKey(42L, false)

        val before = source.observeFavourites().first()
        assertTrue(before.none { it.key == key })

        source.toggle(key)

        val after = source.observeFavourites().first()
        assertTrue(after.any { it.key == key })
    }

    @Test
    fun `toggling twice restores original state`() = runTest {
        val source = FakeFavouritesSource()
        val key = FavouriteKey(42L, false)

        source.toggle(key)
        assertTrue(source.observeFavourites().first().any { it.key == key })

        source.toggle(key)
        assertFalse(source.observeFavourites().first().any { it.key == key })
    }

    @Test
    fun `favourites observed across separate reads`() = runTest {
        val source = FakeFavouritesSource()
        val key1 = FavouriteKey(1L, false)
        val key2 = FavouriteKey(2L, true)

        source.toggle(key1)
        source.toggle(key2)

        val firstRead = source.observeFavourites().first()
        assertEquals(setOf(key1, key2), firstRead.map { it.key }.toSet())

        val secondRead = source.observeFavourites().first()
        assertEquals(setOf(key1, key2), secondRead.map { it.key }.toSet())
    }

    @Test
    fun `photo and video with same mediaStoreId are independent favourites`() = runTest {
        val source = FakeFavouritesSource()
        val photoKey = FavouriteKey(100L, false)
        val videoKey = FavouriteKey(100L, true)

        source.toggle(photoKey)

        val afterPhoto = source.observeFavourites().first()
        assertTrue(afterPhoto.any { it.key == photoKey })
        assertFalse(afterPhoto.any { it.key == videoKey })

        source.toggle(videoKey)

        val both = source.observeFavourites().first()
        assertEquals(setOf(photoKey, videoKey), both.map { it.key }.toSet())

        source.toggle(photoKey)

        val afterPhotoRemoved = source.observeFavourites().first()
        assertFalse(afterPhotoRemoved.any { it.key == photoKey })
        assertTrue(afterPhotoRemoved.any { it.key == videoKey })
    }

    @Test
    fun `toggle emission reflected through observeFavourites flow`() = runTest {
        val source = FakeFavouritesSource()
        val key = FavouriteKey(42L, false)

        val collected = mutableListOf<List<Favourite>>()
        val job = launch {
            source.observeFavourites().collect { collected.add(it) }
        }

        yield()
        assertEquals(1, collected.size)
        assertTrue(collected[0].isEmpty())

        source.toggle(key)

        yield()
        assertEquals(2, collected.size)
        assertTrue(collected[1].any { it.key == key })

        source.toggle(key)

        yield()
        assertEquals(3, collected.size)
        assertFalse(collected[2].any { it.key == key })

        job.cancel()
    }

    @Test
    fun `badge state derivation from item list and favourites list`() {
        val items = listOf(
            TestItem(1L, false),
            TestItem(2L, true),
            TestItem(3L, false),
        )
        val favourites = listOf(
            Favourite(FavouriteKey(1L, false), 100L),
            Favourite(FavouriteKey(3L, false), 200L),
        )
        val favouriteKeys = favourites.map { it.key }.toSet()

        val badges = items.map { FavouriteKey(it.id, it.isVideo) in favouriteKeys }

        assertEquals(listOf(true, false, true), badges)
    }

    @Test
    fun `remove eliminates specified keys from observed favourites`() = runTest {
        val source = FakeFavouritesSource()
        val key1 = FavouriteKey(1L, false)
        val key2 = FavouriteKey(2L, false)
        val key3 = FavouriteKey(3L, false)

        source.toggle(key1)
        source.toggle(key2)
        source.toggle(key3)

        assertEquals(3, source.observeFavourites().first().size)

        source.remove(listOf(key1, key3))

        val remaining = source.observeFavourites().first()
        assertEquals(1, remaining.size)
        assertEquals(key2, remaining.first().key)
    }

    @Test
    fun `move preserves favourite key identity`() = runTest {
        val mediaSource = FakeMediaSource()
        val favouritesSource = FakeFavouritesSource()

        val item = MediaItem(1L, "uri1", "image/jpeg", 1000, "bucket_a", "Album A", "/storage/emulated/0/DCIM/AlbumA/photo.jpg", false)
        mediaSource.addItems(item)

        val key = FavouriteKey(item.id, item.isVideo)
        favouritesSource.toggle(key)

        assertTrue(favouritesSource.observeFavourites().first().any { it.key == key })

        mediaSource.clear()
        val movedItem = MediaItem(1L, "uri1", "image/jpeg", 1000, "bucket_c", "Album C", "/storage/emulated/0/DCIM/AlbumC/photo.jpg", false)
        mediaSource.addItems(movedItem)

        val movedKey = FavouriteKey(movedItem.id, movedItem.isVideo)
        val favouritesAfterMove = favouritesSource.observeFavourites().first()
        assertTrue(favouritesAfterMove.any { it.key == movedKey })
        assertEquals(key, movedKey)
    }

    private data class TestItem(
        val id: Long,
        val isVideo: Boolean,
    )
}
