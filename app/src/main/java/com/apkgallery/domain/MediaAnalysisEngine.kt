package com.apkgallery.domain

import com.apkgallery.data.MediaAnalysisSource
import java.security.MessageDigest

/** Platform boundary for reading media fingerprints. */
interface MediaSignatureReader {
    suspend fun sha256(item: MediaItem): String
    suspend fun differenceHash(item: MediaItem): Long
}

/** Incrementally fills analysis records for a visible snapshot. */
class MediaAnalysisEngine(
    private val source: MediaAnalysisSource,
    private val signatures: MediaSignatureReader,
) {
    suspend fun analyze(visible: List<MediaItem>) {
        val previous = source.read().associateBy { it.key }
        val collisionCounts = visible.asSequence().filter { it.sizeBytes > 0 }
            .groupingBy { it.sizeBytes }.eachCount()
        for (item in visible) {
            val key = item.toFavouriteKey()
            val old = previous[key]?.takeIf {
                it.sizeBytes == item.sizeBytes && it.dateModified == item.dateModified
            }
            val colliding = item.sizeBytes > 0 && collisionCounts[item.sizeBytes]!! > 1
            val hash = if (colliding) old?.contentHash ?: signatures.sha256(item) else old?.contentHash
            val phash = if (!item.isVideo) old?.perceptualHash ?: signatures.differenceHash(item) else null
            val record = MediaAnalysisRecord(key, item.sizeBytes, item.dateModified, hash, phash, old?.topics)
            if (record != old) source.upsert(record)
        }
    }
}
