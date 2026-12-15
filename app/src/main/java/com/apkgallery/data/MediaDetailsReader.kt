package com.apkgallery.data

import com.apkgallery.domain.MediaDetails
import com.apkgallery.domain.MediaItem

/**
 * Reads one item's Media Details on demand. The implementation is an Android
 * adapter (MediaStore query plus EXIF stream); callers only need this seam so
 * the viewer can be tested without touching the platform.
 */
fun interface MediaDetailsReader {
    suspend fun read(item: MediaItem): MediaDetails
}
