package com.apkgallery.data

import com.apkgallery.domain.MediaItem
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

class FakeMediaSourceFlowTest {

    @Test
    fun `observeMediaItems emits initial items`() = runTest {
        val source = FakeMediaSource()
        source.addItems(
            MediaItem(1, "u1", "image/jpeg", 1000, "b", "A", "", false),
        )

        val items = source.observeMediaItems().take(1).toList()

        assertEquals(1, items.size)
        assertEquals(1L, items[0][0].id)
    }

    @Test
    fun `addItems mutation reflected through observeMediaItems`() = runTest {
        val source = FakeMediaSource()

        val collected = mutableListOf<List<MediaItem>>()
        val job = launch {
            source.observeMediaItems().collect { collected.add(it) }
        }

        yield()
        assertEquals(1, collected.size)
        assertEquals(0, collected[0].size)

        source.addItems(
            MediaItem(1, "u1", "image/jpeg", 1000, "b", "A", "", false),
        )

        yield()
        assertEquals(2, collected.size)
        assertEquals(1, collected[1].size)
        assertEquals(1L, collected[1][0].id)

        job.cancel()
    }

    @Test
    fun `clear mutation reflected through observeMediaItems`() = runTest {
        val source = FakeMediaSource()
        source.addItems(
            MediaItem(1, "u1", "image/jpeg", 1000, "b", "A", "", false),
        )

        val collected = mutableListOf<List<MediaItem>>()
        val job = launch {
            source.observeMediaItems().collect { collected.add(it) }
        }

        yield()
        assertEquals(1, collected.size)
        assertEquals(1, collected[0].size)

        source.clear()

        yield()
        assertEquals(2, collected.size)
        assertEquals(0, collected[1].size)

        job.cancel()
    }

    @Test
    fun `nomedia exclusion reflected through observeMediaItems`() = runTest {
        val source = FakeMediaSource()
        source.addItems(
            MediaItem(1, "u1", "image/jpeg", 1000, "visible", "V", "", false),
            MediaItem(2, "u2", "image/jpeg", 1000, "hidden", "H", "", false),
        )

        val collected = mutableListOf<List<MediaItem>>()
        val job = launch {
            source.observeMediaItems().collect { collected.add(it) }
        }

        yield()
        assertEquals(2, collected[0].size)

        source.addNoMediaFolder("hidden")

        yield()
        assertEquals(2, collected.size)
        assertEquals(1, collected[1].size)
        assertEquals("visible", collected[1][0].bucketId)

        job.cancel()
    }
}
