package com.apkgallery.ui.components

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/**
 * Tile bounds in root coordinates for drag-selection hit-testing.
 *
 * Bounds are published by every tile as it is positioned; entries for cells
 * that have scrolled out of view are pruned on each lookup so the map never
 * grows with the size of an Album. The map is remembered once by the grid and
 * survives recomposition while a stroke is in flight.
 */
internal class DragSelectionState {
    private val tileBoundsInRoot = mutableStateMapOf<String, Rect>()

    fun onTilePositioned(key: String, bounds: Rect) {
        tileBoundsInRoot[key] = bounds
    }

    /**
     * Resolves the tile under a point expressed relative to the dragged tile.
     * Returns null when the gesture has not moved onto a known, visible tile.
     */
    fun dragHitKey(
        draggingTileKey: String,
        positionInTile: Offset,
        visibleKeys: Set<String>,
    ): String? {
        val origin = tileBoundsInRoot[draggingTileKey]?.topLeft ?: return null
        val rootPosition = origin + positionInTile
        tileBoundsInRoot.keys.retainAll(visibleKeys)
        return tileBoundsInRoot.entries.firstOrNull { (key, bounds) ->
            key in visibleKeys && bounds.contains(rootPosition)
        }?.key
    }
}
