package com.apkgallery.ui.components

import com.apkgallery.domain.FavouriteKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BulkActionsLogicTest {

    private val key1 = FavouriteKey(1L, false)
    private val key2 = FavouriteKey(2L, true)
    private val key3 = FavouriteKey(3L, false)

    @Test
    fun `itemsToFavourite returns only non-favourited keys from selection`() {
        val selection = setOf(key1, key2, key3)
        val alreadyFavourited = setOf(key1, key2)

        val result = BulkFavouriteLogic.itemsToFavourite(selection, alreadyFavourited)

        assertEquals(setOf(key3), result)
    }

    @Test
    fun `itemsToFavourite returns empty when all selected are already favourited`() {
        val selection = setOf(key1, key2)
        val alreadyFavourited = setOf(key1, key2)

        val result = BulkFavouriteLogic.itemsToFavourite(selection, alreadyFavourited)

        assertTrue(result.isEmpty())
    }

    @Test
    fun `itemsToFavourite returns all when none are favourited`() {
        val selection = setOf(key1, key2, key3)
        val alreadyFavourited = emptySet<FavouriteKey>()

        val result = BulkFavouriteLogic.itemsToFavourite(selection, alreadyFavourited)

        assertEquals(selection, result)
    }

    @Test
    fun `itemsToUnfavourite returns only favourited keys from selection`() {
        val selection = setOf(key1, key2, key3)
        val alreadyFavourited = setOf(key1, key2)

        val result = BulkFavouriteLogic.itemsToUnfavourite(selection, alreadyFavourited)

        assertEquals(setOf(key1, key2), result)
    }

    @Test
    fun `itemsToUnfavourite returns empty when none selected are favourited`() {
        val selection = setOf(key1, key2)
        val alreadyFavourited = setOf(key3)

        val result = BulkFavouriteLogic.itemsToUnfavourite(selection, alreadyFavourited)

        assertTrue(result.isEmpty())
    }

    @Test
    fun `itemsToUnfavourite returns all when all are favourited`() {
        val selection = setOf(key1, key2)
        val alreadyFavourited = setOf(key1, key2)

        val result = BulkFavouriteLogic.itemsToUnfavourite(selection, alreadyFavourited)

        assertEquals(selection, result)
    }

    @Test
    fun `itemsToFavourite and itemsToUnfavourite are complementary over selection`() {
        val selection = setOf(key1, key2, key3)
        val alreadyFavourited = setOf(key1)

        val toFav = BulkFavouriteLogic.itemsToFavourite(selection, alreadyFavourited)
        val toUnfav = BulkFavouriteLogic.itemsToUnfavourite(selection, alreadyFavourited)

        assertEquals(setOf(key2, key3), toFav)
        assertEquals(setOf(key1), toUnfav)
        assertEquals(selection, toFav + toUnfav)
    }
}
