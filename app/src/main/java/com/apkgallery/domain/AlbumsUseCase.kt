package com.apkgallery.domain

object AlbumsUseCase {

    fun deriveAlbums(mediaItems: List<MediaItem>): List<Album> {
        return mediaItems
            .groupBy { it.bucketId }
            .values
            .map { items ->
                val cover = items.maxBy { it.dateAdded }
                Album(
                    name = cover.bucketDisplayName,
                    bucketId = cover.bucketId,
                    itemCount = items.size,
                    cover = cover,
                    lastModified = items.maxOf { it.dateAdded },
                )
            }
            .sortedByDescending { it.lastModified }
    }
}
