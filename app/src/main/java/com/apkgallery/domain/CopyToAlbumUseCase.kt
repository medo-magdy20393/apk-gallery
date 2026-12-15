package com.apkgallery.domain

/**
 * Pure decisions behind "Copy to album": where the copy lands and what it is
 * called. The MediaStore work itself lives in MediaActions; keeping the
 * planning here makes the destination and naming rules JVM-testable.
 */
object CopyToAlbumUseCase {

    /** Validates raw MediaStore metadata before grid paths can be normalized. */
    fun destinationRelativePath(volumeName: String, rawRelativePath: String?): String {
        require(volumeName == "external_primary") { "Copying to a secondary volume is not supported" }
        require(!rawRelativePath.isNullOrBlank()) { "Target album path is unavailable" }
        return MediaPaths.deriveRelativeDirectory(rawRelativePath)
    }

    /**
     * A copy keeps the original's display name, so it is recognisable in its
     * new Album. When that name is unavailable, a stable name by media kind
     * keeps the insert valid — MediaStore needs a name and an extension to
     * derive the stored file.
     */
    fun displayName(sourceName: String?, isVideo: Boolean): String {
        val name = sourceName?.trim().orEmpty()
        if (name.isNotEmpty()) return name
        return if (isVideo) "video.mp4" else "photo.jpg"
    }
}
