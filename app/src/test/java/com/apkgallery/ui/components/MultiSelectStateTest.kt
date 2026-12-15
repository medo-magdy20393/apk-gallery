package com.apkgallery.ui.components

import com.apkgallery.domain.FavouriteKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiSelectStateTest {

    private val key1 = FavouriteKey(1L, false)
    private val key2 = FavouriteKey(2L, true)
    private val key3 = FavouriteKey(3L, false)

    @Test
    fun `startSelect enters selecting mode and selects the given key`() {
        val state = MultiSelectState().startSelect(key1)

        assertTrue(state.isSelecting)
        assertEquals(setOf(key1), state.selectedKeys)
        assertEquals(1, state.selectionCount)
    }

    @Test
    fun `toggle adds a key when not already selected`() {
        val state = MultiSelectState(isSelecting = true, selectedKeys = setOf(key1)).toggle(key2)

        assertTrue(state.isSelecting)
        assertEquals(setOf(key1, key2), state.selectedKeys)
        assertEquals(2, state.selectionCount)
    }

    @Test
    fun `toggle removes a key when already selected`() {
        val state = MultiSelectState(isSelecting = true, selectedKeys = setOf(key1, key2)).toggle(key1)

        assertTrue(state.isSelecting)
        assertEquals(setOf(key2), state.selectedKeys)
        assertEquals(1, state.selectionCount)
    }

    @Test
    fun `multiple toggles cycle correctly`() {
        var state = MultiSelectState()
        state = state.toggle(key1)
        assertTrue(state.isSelecting)
        assertEquals(setOf(key1), state.selectedKeys)

        state = state.toggle(key1)
        assertEquals(emptySet<FavouriteKey>(), state.selectedKeys)
        assertFalse(state.isSelecting)
    }

    @Test
    fun `clear resets to initial state`() {
        val state = MultiSelectState(
            isSelecting = true,
            selectedKeys = setOf(key1, key2, key3),
        ).clear()

        assertFalse(state.isSelecting)
        assertEquals(emptySet<FavouriteKey>(), state.selectedKeys)
        assertEquals(0, state.selectionCount)
    }

    @Test
    fun `startSelect replaces existing selection with single key`() {
        val state = MultiSelectState(
            isSelecting = true,
            selectedKeys = setOf(key2, key3),
        ).startSelect(key1)

        assertTrue(state.isSelecting)
        assertEquals(setOf(key1), state.selectedKeys)
    }

    @Test
    fun `toggle via long-press in selecting mode behaves same as toggle`() {
        val state = MultiSelectState(isSelecting = true, selectedKeys = setOf(key1))
        val toggled = state.toggle(key1)

        assertEquals(emptySet<FavouriteKey>(), toggled.selectedKeys)
        assertFalse(toggled.isSelecting)
    }

    @Test
    fun `deselecting last item exits selecting mode`() {
        val state = MultiSelectState(isSelecting = true, selectedKeys = setOf(key1)).toggle(key1)

        assertFalse(state.isSelecting)
        assertEquals(0, state.selectionCount)
    }

    @Test
    fun `selectAll selects every given key`() {
        val state = MultiSelectState().selectAll(setOf(key1, key2, key3))

        assertTrue(state.isSelecting)
        assertEquals(setOf(key1, key2, key3), state.selectedKeys)
        assertEquals(3, state.selectionCount)
    }

    @Test
    fun `selectAll with empty set stays out of selecting mode`() {
        val state = MultiSelectState().selectAll(emptySet())

        assertFalse(state.isSelecting)
        assertEquals(0, state.selectionCount)
    }

    @Test
    fun `clearSelection empties keys but stays in selecting mode`() {
        val state = MultiSelectState(isSelecting = true, selectedKeys = setOf(key1, key2))
            .clearSelection()

        assertTrue(state.isSelecting)
        assertEquals(emptySet<FavouriteKey>(), state.selectedKeys)
        assertEquals(0, state.selectionCount)
    }

    @Test
    fun `selectAll output partitions through bulk favourite logic`() {
        val state = MultiSelectState().selectAll(setOf(key1, key2))
        val alreadyFavourite = setOf(key2)

        assertEquals(setOf(key1), BulkFavouriteLogic.itemsToFavourite(state.selectedKeys, alreadyFavourite))
        assertEquals(setOf(key2), BulkFavouriteLogic.itemsToUnfavourite(state.selectedKeys, alreadyFavourite))
    }

    @Test
    fun `multiple selection counts correctly`() {
        val state = MultiSelectState(
            isSelecting = true,
            selectedKeys = setOf(key1, key2, key3),
        )
        assertEquals(3, state.selectionCount)
    }
}
