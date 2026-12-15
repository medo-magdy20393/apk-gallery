package com.apkgallery.ui.components

import com.apkgallery.domain.FavouriteKey

data class MultiSelectState(
    val isSelecting: Boolean = false,
    val selectedKeys: Set<FavouriteKey> = emptySet(),
) {
    val selectionCount: Int get() = selectedKeys.size

    fun toggle(key: FavouriteKey): MultiSelectState {
        val newKeys = if (key in selectedKeys) {
            selectedKeys - key
        } else {
            selectedKeys + key
        }
        return copy(isSelecting = newKeys.isNotEmpty(), selectedKeys = newKeys)
    }

    fun startSelect(key: FavouriteKey): MultiSelectState {
        return copy(isSelecting = true, selectedKeys = setOf(key))
    }

    fun selectAll(keys: Set<FavouriteKey>): MultiSelectState {
        return copy(isSelecting = keys.isNotEmpty(), selectedKeys = keys)
    }

    /**
     * Empties the selection but stays in selecting mode (unlike [clear]),
     * so the user can restart a selection without long-pressing again.
     * Bulk actions stay disabled while empty (see MediaGridContent guards).
     */
    fun clearSelection(): MultiSelectState {
        return copy(isSelecting = true, selectedKeys = emptySet())
    }

    fun clear(): MultiSelectState = MultiSelectState()
}

object BulkFavouriteLogic {
    fun itemsToFavourite(
        selectedKeys: Set<FavouriteKey>,
        favouriteKeys: Set<FavouriteKey>,
    ): Set<FavouriteKey> {
        return selectedKeys - favouriteKeys
    }

    fun itemsToUnfavourite(
        selectedKeys: Set<FavouriteKey>,
        favouriteKeys: Set<FavouriteKey>,
    ): Set<FavouriteKey> {
        return selectedKeys.intersect(favouriteKeys)
    }
}
