package com.apkgallery.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsSourceTest {
    @Test
    fun fakeDefaultsToThreeAndClampsValues() = runBlocking {
        val settings = FakeSettingsSource()
        assertEquals(3, settings.gridColumns.first())

        settings.setGridColumns(99)
        assertEquals(6, settings.gridColumns.first())
        settings.setGridColumns(-5)
        assertEquals(2, settings.gridColumns.first())
    }
}
