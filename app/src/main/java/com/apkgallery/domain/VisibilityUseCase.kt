package com.apkgallery.domain

/** Applies the shared folder visibility rule without depending on Android APIs. */
object VisibilityUseCase {
    fun visibleItems(
        items: List<MediaItem>,
        ignoredBucketIds: Set<String>,
        lockedBucketIds: Set<String>,
        isUnlocked: Boolean,
    ): List<MediaItem> = items.filter { item ->
        item.bucketId !in ignoredBucketIds &&
            (isUnlocked || item.bucketId !in lockedBucketIds)
    }
}
