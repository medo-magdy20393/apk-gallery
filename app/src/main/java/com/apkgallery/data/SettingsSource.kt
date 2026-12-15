package com.apkgallery.data

import kotlinx.coroutines.flow.Flow

interface SettingsSource {
    val gridColumns: Flow<Int>
    suspend fun setGridColumns(count: Int)
}

fun sanitizeGridColumns(count: Int): Int = count.coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)

const val DEFAULT_GRID_COLUMNS = 3
const val MIN_GRID_COLUMNS = 2
const val MAX_GRID_COLUMNS = 6
