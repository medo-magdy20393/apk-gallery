package com.apkgallery.ui.components

import com.apkgallery.data.MAX_GRID_COLUMNS
import com.apkgallery.data.MIN_GRID_COLUMNS

/** Pure cumulative zoom rule: one column step for each threshold crossed. */
class GridColumnPinch(
    private val threshold: Float = 1.2f,
) {
    private var accumulatedZoom = 1f

    fun onZoom(zoomChange: Float, currentColumns: Int): Int {
        accumulatedZoom *= zoomChange
        var columns = currentColumns.coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)
        while (accumulatedZoom >= threshold && columns > MIN_GRID_COLUMNS) {
            accumulatedZoom /= threshold
            columns--
        }
        while (accumulatedZoom <= 1f / threshold && columns < MAX_GRID_COLUMNS) {
            accumulatedZoom *= threshold
            columns++
        }
        if (columns == MIN_GRID_COLUMNS && accumulatedZoom > 1f) accumulatedZoom = 1f
        if (columns == MAX_GRID_COLUMNS && accumulatedZoom < 1f) accumulatedZoom = 1f
        return columns
    }

    fun reset() {
        accumulatedZoom = 1f
    }
}
