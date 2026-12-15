package com.apkgallery.domain

import com.apkgallery.data.FakeFavouritesSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavouritesSectionUseCaseTest {

    @Test
    fun `favourites across multiple albums all appear`() {
        val items = listOf(
            MediaItem(1L, "u1", "image/jpeg", 1000, "a", "A", "", false),
            MediaItem(2L, "u2", "image/jpeg", 2000, "b", "B", "", false),
            MediaItem(3L, "u3", "image/jpeg", 3000, "a", "A", "", false),
        )
        val favourites = listOf(
            Favourite(FavouriteKey(1L, false), 100L),
            Favourite(FavouriteKey(3L, false), 200L),
        )

        val result = FavouritesSectionUseCase.compute(items, favourites)

        assertEquals(2, result.favouritedItems.size)
        assertEquals(1L, result.favouritedItems[0].id)
        assertEquals(3L, result.favouritedItems[1].id)
    }

    @Test
    fun `non-favourited items excluded`() {
        val items = listOf(
            MediaItem(1L, "u1", "image/jpeg", 1000, "a", "A", "", false),
            MediaItem(2L, "u2", "image/jpeg", 2000, "a", "A", "", false),
        )
        val favourites = listOf(
            Favourite(FavouriteKey(1L, false), 100L),
        )

        val result = FavouritesSectionUseCase.compute(items, favourites)

        assertEquals(1, result.favouritedItems.size)
        assertEquals(1L, result.favouritedItems.first().id)
    }

    @Test
    fun `most recently favourited item is the cover`() {
        val items = listOf(
            MediaItem(1L, "u1", "image/jpeg", 1000, "a", "A", "", false),
            MediaItem(2L, "u2", "image/jpeg", 2000, "a", "A", "", false),
        )
        val favourites = listOf(
            Favourite(FavouriteKey(1L, false), 100L),
            Favourite(FavouriteKey(2L, false), 300L),
        )

        val result = FavouritesSectionUseCase.compute(items, favourites)

        assertNotNull(result.cover)
        assertEquals(2L, result.cover!!.id)
    }

    @Test
    fun `cover is null when no favourites exist`() {
        val items = listOf(
            MediaItem(1L, "u1", "image/jpeg", 1000, "a", "A", "", false),
        )
        val favourites = emptyList<Favourite>()

        val result = FavouritesSectionUseCase.compute(items, favourites)

        assertNull(result.cover)
        assertTrue(result.favouritedItems.isEmpty())
    }

    @Test
    fun `photo and video with same id are independent favourites`() {
        val items = listOf(
            MediaItem(1L, "u1", "image/jpeg", 1000, "a", "A", "", false),
            MediaItem(1L, "u2", "video/mp4", 2000, "a", "A", "", true),
        )
        val favourites = listOf(
            Favourite(FavouriteKey(1L, false), 100L),
        )

        val result = FavouritesSectionUseCase.compute(items, favourites)

        assertEquals(1, result.favouritedItems.size)
        assertTrue(result.favouritedItems.none { it.isVideo })
    }

    @Test
    fun `stale keys reported for favourited items missing from list`() {
        val items = listOf(
            MediaItem(1L, "u1", "image/jpeg", 1000, "a", "A", "", false),
        )
        val favourites = listOf(
            Favourite(FavouriteKey(1L, false), 100L),
            Favourite(FavouriteKey(2L, false), 200L),
            Favourite(FavouriteKey(3L, true), 300L),
        )

        val result = FavouritesSectionUseCase.compute(items, favourites)

        assertEquals(setOf(FavouriteKey(2L, false), FavouriteKey(3L, true)), result.staleKeys)
    }

    @Test
    fun `no stale keys when all favourites match existing items`() {
        val items = listOf(
            MediaItem(1L, "u1", "image/jpeg", 1000, "a", "A", "", false),
            MediaItem(2L, "u2", "image/jpeg", 2000, "b", "B", "", false),
        )
        val favourites = listOf(
            Favourite(FavouriteKey(1L, false), 100L),
            Favourite(FavouriteKey(2L, false), 200L),
        )

        val result = FavouritesSectionUseCase.compute(items, favourites)

        assertTrue(result.staleKeys.isEmpty())
    }

    @Test
    fun `empty complete item list makes all favourites stale`() {
        val items = emptyList<MediaItem>()
        val favourites = listOf(
            Favourite(FavouriteKey(1L, false), 100L),
            Favourite(FavouriteKey(2L, false), 200L),
        )

        val result = FavouritesSectionUseCase.compute(items, favourites)

        assertEquals(setOf(FavouriteKey(1L, false), FavouriteKey(2L, false)), result.staleKeys)
        assertTrue(result.favouritedItems.isEmpty())
        assertNull(result.cover)
    }

    @Test
    fun `removing stale keys via fake updates observed favourites`() = runTest {
        val source = FakeFavouritesSource()
        val key1 = FavouriteKey(1L, false)
        val key2 = FavouriteKey(2L, false)

        source.toggle(key1)
        source.toggle(key2)

        val items = listOf(
            MediaItem(1L, "u1", "image/jpeg", 1000, "a", "A", "", false),
        )
        val initialFavourites = source.observeFavourites().first()

        val result = FavouritesSectionUseCase.compute(items, initialFavourites)
        assertEquals(setOf(key2), result.staleKeys)

        source.remove(result.staleKeys)

        val after = source.observeFavourites().first()
        assertEquals(1, after.size)
        assertEquals(key1, after.first().key)
    }
}
