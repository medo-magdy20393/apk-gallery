package com.apkgallery.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaAnalysisRecordTest {
    @Test fun completionMatchesMediaTypeAndSizeCollisionRequirements() {
        val photo = item(1)
        val video = item(2, isVideo = true)

        assertTrue(record(photo, perceptualHash = 42L).isCompleteFor(photo, requiresContentHash = false))
        assertFalse(record(photo, perceptualHash = null).isCompleteFor(photo, requiresContentHash = false))
        assertFalse(record(video).isCompleteFor(video, requiresContentHash = true))
        assertTrue(record(video).isCompleteFor(video, requiresContentHash = false))
    }

    private fun record(item: MediaItem, perceptualHash: Long? = null) = MediaAnalysisRecord(
        key = item.toFavouriteKey(), sizeBytes = item.sizeBytes, dateModified = item.dateModified,
        contentHash = null, perceptualHash = perceptualHash, topics = null,
    )

    private fun item(id: Long, isVideo: Boolean = false) = MediaItem(
        id = id, uri = "content://media/$id", mimeType = if (isVideo) "video/mp4" else "image/jpeg",
        dateAdded = 0, bucketId = "bucket", bucketDisplayName = "Bucket", relativePath = "",
        isVideo = isVideo, sizeBytes = 100, dateModified = 10,
    )
}
