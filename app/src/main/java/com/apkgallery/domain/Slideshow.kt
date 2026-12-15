package com.apkgallery.domain

/** Returns the next photo after [currentIndex], or null when none remain. */
fun nextSlideshowPhotoIndex(items: List<MediaItem>, currentIndex: Int): Int? {
    if (currentIndex !in items.indices) return null
    return (currentIndex + 1 until items.size).firstOrNull { !items[it].isVideo }
}
