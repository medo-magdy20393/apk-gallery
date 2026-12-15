package com.apkgallery.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeSettingsSource(initialColumns: Int = DEFAULT_GRID_COLUMNS) : SettingsSource {
    private val columns = MutableStateFlow(sanitizeGridColumns(initialColumns))
    override val gridColumns: Flow<Int> = columns.asStateFlow()

    override suspend fun setGridColumns(count: Int) {
        columns.value = sanitizeGridColumns(count)
    }
}
