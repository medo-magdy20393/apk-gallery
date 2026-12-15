package com.apkgallery.domain

/** The media collections Gallery can currently read. */
enum class MediaAccess {
    None,
    PhotosOnly,
    SelectedPhotos,
    Full,
}

/** Resolves Android's versioned media grants without depending on Android APIs. */
object MediaAccessResolver {
    fun resolve(
        sdkInt: Int,
        hasLegacyStorage: Boolean = false,
        hasImages: Boolean = false,
        hasVideos: Boolean = false,
        hasSelectedPhotos: Boolean = false,
    ): MediaAccess = when {
        sdkInt < 33 -> if (hasLegacyStorage) MediaAccess.Full else MediaAccess.None
        hasImages && hasVideos -> MediaAccess.Full
        sdkInt >= 34 && hasSelectedPhotos -> MediaAccess.SelectedPhotos
        hasImages -> MediaAccess.PhotosOnly
        else -> MediaAccess.None
    }
}

/**
 * Android 14 can report both legacy media grants as granted while restricting
 * MediaStore to the user's selected items when an app has not opted into the
 * selected-media permission flow. Such grants are not safe evidence for purge.
 */
object MediaAccessTrustPolicy {
    fun forStaleFavouritePurge(
        sdkInt: Int,
        resolvedAccess: MediaAccess,
        requestsSelectedPhotosOptIn: Boolean,
    ): MediaAccess = if (
        sdkInt >= 34 &&
        resolvedAccess == MediaAccess.Full &&
        !requestsSelectedPhotosOptIn
    ) {
        MediaAccess.SelectedPhotos
    } else {
        resolvedAccess
    }
}

/** Favourites are removable only when the snapshot represents everything. */
object StaleFavouritePolicy {
    fun shouldPurge(access: MediaAccess, lockedBucketIds: Set<String>): Boolean =
        access == MediaAccess.Full && lockedBucketIds.isEmpty()
}
