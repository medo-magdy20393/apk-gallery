package com.apkgallery.data

import com.apkgallery.domain.MediaItem
import com.apkgallery.domain.MediaAccess
import com.apkgallery.domain.StaleFavouritePolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MediaSnapshotTest {

    private fun item(id: Long) = MediaItem(
        id = id,
        uri = "u$id",
        mimeType = "image/jpeg",
        dateAdded = 1000L,
        bucketId = "b",
        bucketDisplayName = "A",
        relativePath = "",
        isVideo = false,
    )

    @Test
    fun `failed query emits no snapshot and a later refresh recovers`() = runTest {
        var unreadable = true
        val snapshot = MediaSnapshot(
            query = {
                if (unreadable) throw SecurityException("no permission")
                listOf(item(1))
            },
            scope = backgroundScope,
        )

        val emitted = mutableListOf<List<MediaItem>>()
        val collector = launch { snapshot.observe().map { it.items }.toList(emitted) }
        runCurrent()

        // An unreadable collection must not publish an authoritative empty
        // snapshot (HomeViewModel would purge Favourites from it).
        snapshot.refresh()
        runCurrent()
        assertEquals(0, emitted.size)

        unreadable = false
        snapshot.refresh()
        runCurrent()
        assertEquals(1, emitted.size)
        assertEquals(listOf(item(1)), emitted[0])

        collector.cancel()
    }

    @Test
    fun `refresh burst conflates and newest query wins`() = runTest {
        val firstQuery = CompletableDeferred<Unit>()
        val started = mutableListOf<Int>()
        var calls = 0
        val snapshot = MediaSnapshot(
            query = {
                val n = ++calls
                started.add(n)
                if (n == 1) firstQuery.await()
                listOf(item(n.toLong()))
            },
            scope = backgroundScope,
        )

        val latest = mutableListOf<List<MediaItem>>()
        val collector = launch { snapshot.observe().map { it.items }.toList(latest) }
        runCurrent()

        snapshot.refresh()
        runCurrent()
        assertEquals(listOf(1), started)

        // New refreshes cancel a stale in-flight query; the burst is conflated
        // into one replacement query and queries never overlap.
        repeat(5) { snapshot.refresh() }
        runCurrent()
        assertEquals(listOf(1, 2), started)

        firstQuery.complete(Unit)
        runCurrent()
        assertEquals(listOf(1, 2), started)
        assertEquals(2L, latest.last()[0].id)

        collector.cancel()
    }

    @Test
    fun `each emission carries its own purge provenance`() = runTest {
        var full = false
        val snapshot = MediaSnapshot(
            query = { listOf(item(if (full) 2 else 1)) },
            scope = backgroundScope,
            queryWithProvenance = {
                MediaSnapshotValue(listOf(item(if (full) 2 else 1)), completeFullVisibility = full)
            },
        )
        val emitted = mutableListOf<MediaSnapshotValue>()
        val collector = launch { snapshot.observe().toList(emitted) }
        runCurrent()
        snapshot.refresh()
        runCurrent()
        full = true
        snapshot.refresh()
        runCurrent()
        assertEquals(listOf(false, false, true), emitted.map { it.completeFullVisibility })
        assertEquals(listOf(1L, 1L, 2L), emitted.map { it.items.single().id })
        assertEquals(
            true,
            emitted.last().completeFullVisibility && StaleFavouritePolicy.shouldPurge(MediaAccess.Full, emptySet()),
        )
        collector.cancel()
    }

    @Test
    fun `obsolete in-flight query is cancelled when permissions refresh`() = runTest {
        val firstStarted = CompletableDeferred<Unit>()
        val oldQuery = CompletableDeferred<List<MediaItem>>()
        var calls = 0
        val snapshot = MediaSnapshot(
            query = {
                calls++
                if (calls == 1) {
                    firstStarted.complete(Unit)
                    oldQuery.await()
                } else listOf(item(2))
            },
            scope = backgroundScope,
        )
        val emitted = mutableListOf<MediaSnapshotValue>()
        val collector = launch { snapshot.observe().toList(emitted) }
        runCurrent()
        snapshot.refresh()
        runCurrent()
        firstStarted.await()
        snapshot.refresh()
        runCurrent()
        oldQuery.complete(listOf(item(1)))
        runCurrent()
        assertEquals(listOf(2L), emitted.single().items.map { it.id })
        collector.cancel()
    }

    @Test
    fun `refresh immediately invalidates prior purge authority`() = runTest {
        var fail = false
        val snapshot = MediaSnapshot(
            query = { if (fail) throw SecurityException("revoked") else listOf(item(1)) },
            scope = backgroundScope,
            queryWithProvenance = {
                if (fail) throw SecurityException("revoked")
                MediaSnapshotValue(listOf(item(1)), completeFullVisibility = true)
            },
        )
        val emitted = mutableListOf<MediaSnapshotValue>()
        val collector = launch { snapshot.observe().toList(emitted) }
        runCurrent()
        snapshot.refresh()
        runCurrent()
        assertEquals(true, emitted.last().completeFullVisibility)
        val prior = emitted.last()
        fail = true
        snapshot.refresh()
        assertEquals(false, snapshot.isCurrentForPurge(prior))
        runCurrent()
        assertEquals(false, emitted.last().completeFullVisibility)
        collector.cancel()
    }

    @Test
    fun `cached snapshot loses authority synchronously before invalidation is collected`() = runTest {
        val snapshot = MediaSnapshot(
            query = { listOf(item(1)) },
            scope = backgroundScope,
            queryWithProvenance = {
                MediaSnapshotValue(listOf(item(1)), completeFullVisibility = true)
            },
        )
        val emitted = mutableListOf<MediaSnapshotValue>()
        val collector = launch { snapshot.observe().toList(emitted) }
        runCurrent()
        snapshot.refresh()
        runCurrent()
        val cached = emitted.last()
        assertEquals(true, snapshot.isCurrentForPurge(cached))

        // A combine may still hold `cached` while the invalidation emission is pending.
        snapshot.invalidateAuthority()
        assertEquals(false, snapshot.isCurrentForPurge(cached))
        collector.cancel()
    }
}
