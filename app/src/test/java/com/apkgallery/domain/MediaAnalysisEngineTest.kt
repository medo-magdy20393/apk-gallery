package com.apkgallery.domain

import com.apkgallery.data.MediaAnalysisSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaAnalysisEngineTest {
    @Test fun incrementalReuseAndNewCollisionsIncludeVideos() = runBlocking {
        val source = InMemoryAnalysisSource()
        val reader = CountingReader()
        val engine = MediaAnalysisEngine(source, reader)
        val photo = item(1)
        engine.analyze(listOf(photo))
        assertEquals(1, reader.photoHashes)
        engine.analyze(listOf(photo))
        assertEquals(1, reader.photoHashes)

        val video = item(2, video = true)
        engine.analyze(listOf(photo, video))
        assertEquals(2, reader.shaHashes)
        assertEquals("sha-1", source.rows.value.first { it.key == photo.toFavouriteKey() }.contentHash)
        assertEquals("sha-2", source.rows.value.first { it.key == video.toFavouriteKey() }.contentHash)
        assertNull(source.rows.value.first { it.key == video.toFavouriteKey() }.perceptualHash)
    }

    @Test fun interruptedAnalysisKeepsPreviouslyWrittenRows() = runBlocking {
        val source = InMemoryAnalysisSource()
        val seed = item(1)
        source.upsert(MediaAnalysisRecord(seed.toFavouriteKey(), seed.sizeBytes, seed.dateModified, null, 5L, null))
        val reader = CountingReader(failSha = true)
        try {
            MediaAnalysisEngine(source, reader).analyze(listOf(seed, item(2)))
            throw AssertionError("expected signature failure")
        } catch (_: IllegalStateException) {
            assertEquals(1, source.rows.value.size)
            assertEquals(5L, source.rows.value.single().perceptualHash)
        }
    }

    @Test fun sourceSupportsObserveRetainAndClear() = runBlocking {
        val source = InMemoryAnalysisSource()
        val first = item(1)
        val second = item(2)
        val row = MediaAnalysisRecord(first.toFavouriteKey(), first.sizeBytes, first.dateModified, null, null, null)
        source.upsert(row)
        assertEquals(listOf(row), source.observe().first())
        source.upsert(row.copy(key = second.toFavouriteKey()))
        source.retainOnly(setOf(first.toFavouriteKey()))
        assertEquals(listOf(row), source.read())
        source.clear()
        assertEquals(emptyList<MediaAnalysisRecord>(), source.read())
    }

    private fun item(id: Long, video: Boolean = false) = MediaItem(
        id = id, uri = "content://media/$id", mimeType = if (video) "video/mp4" else "image/jpeg",
        dateAdded = 0, bucketId = "bucket", bucketDisplayName = "Bucket", relativePath = "",
        isVideo = video, sizeBytes = 100, dateModified = 10,
    )

    private class CountingReader(private val failSha: Boolean = false) : MediaSignatureReader {
        var photoHashes = 0
        var shaHashes = 0
        override suspend fun sha256(item: MediaItem): String {
            shaHashes++
            if (failSha) error("interrupted")
            return "sha-${item.id}"
        }
        override suspend fun differenceHash(item: MediaItem): Long { photoHashes++; return item.id }
    }

    private class InMemoryAnalysisSource : MediaAnalysisSource {
        val rows = MutableStateFlow<List<MediaAnalysisRecord>>(emptyList())
        override fun observe(): Flow<List<MediaAnalysisRecord>> = rows
        override suspend fun read() = rows.value
        override suspend fun upsert(record: MediaAnalysisRecord) {
            rows.value = rows.value.filterNot { it.key == record.key } + record
        }
        override suspend fun retainOnly(keys: Set<FavouriteKey>) {
            rows.value = rows.value.filter { it.key in keys }
        }
        override suspend fun clear() { rows.value = emptyList() }
    }
}
