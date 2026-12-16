package com.apkgallery.domain

data class MediaItem(
    val id: Long,
    val uri: String,
    val mimeType: String,
    val dateAdded: Long,
    val bucketId: String,
    val bucketDisplayName: String,
    val relativePath: String,
    val isVideo: Boolean,
    val durationMs: Long = 0,
    /** File display name, e.g. "IMG_0001.jpg"; Search matches against it. */
    val name: String = "",
    val sizeBytes: Long = 0,
    /** Modified time in epoch milliseconds; zero means unknown. */
    val dateModified: Long = 0,
)

fun MediaItem.toFavouriteKey(): FavouriteKey = FavouriteKey(id, isVideo)
