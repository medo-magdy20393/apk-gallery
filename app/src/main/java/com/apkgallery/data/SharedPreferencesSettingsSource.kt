package com.apkgallery.data

import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class SharedPreferencesSettingsSource(
    private val preferences: SharedPreferences,
) : SettingsSource {
    private val columns = MutableStateFlow(
        sanitizeGridColumns(preferences.getInt(KEY_GRID_COLUMNS, DEFAULT_GRID_COLUMNS)),
    )

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        if (key == KEY_GRID_COLUMNS) {
            columns.value = sanitizeGridColumns(prefs.getInt(KEY_GRID_COLUMNS, DEFAULT_GRID_COLUMNS))
        }
    }

    init {
        preferences.registerOnSharedPreferenceChangeListener(listener)
    }

    override val gridColumns: Flow<Int> = columns.asStateFlow()

    override suspend fun setGridColumns(count: Int) {
        val sanitized = sanitizeGridColumns(count)
        columns.value = sanitized
        preferences.edit().putInt(KEY_GRID_COLUMNS, sanitized).apply()
    }

    private companion object {
        const val KEY_GRID_COLUMNS = "grid_columns"
    }
}
