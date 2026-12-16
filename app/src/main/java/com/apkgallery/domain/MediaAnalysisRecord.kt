package com.apkgallery.domain

data class MediaAnalysisRecord(
    val key: FavouriteKey,
    val sizeBytes: Long,
    val dateModified: Long,
    val contentHash: String?,
    val perceptualHash: Long?,
    val topics: String?,
)

fun MediaAnalysisRecord?.isCompleteFor(item: MediaItem, requiresContentHash: Boolean): Boolean =
    this != null && key == item.toFavouriteKey() && sizeBytes == item.sizeBytes &&
        dateModified == item.dateModified && (item.isVideo || perceptualHash != null) &&
        (!requiresContentHash || contentHash != null)
