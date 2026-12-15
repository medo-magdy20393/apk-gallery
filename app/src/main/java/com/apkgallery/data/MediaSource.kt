package com.apkgallery.data

import com.apkgallery.domain.MediaItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class MediaSnapshotValue(
    val items: List<MediaItem>,
    val completeFullVisibility: Boolean = false,
)

interface MediaSource {
    suspend fun getMediaItems(): List<MediaItem>
    fun observeMediaItems(): Flow<List<MediaItem>>

    /** Legacy/fake sources do not establish purge provenance. */
    fun observeMediaSnapshots(): Flow<MediaSnapshotValue> =
        observeMediaItems().map { MediaSnapshotValue(it) }

    /** Sources without Android runtime request history remain conservative. */
    fun recordAdaptedRequestResult(granted: Boolean) = Unit

    /** Revalidate authority at the instant a caller is about to purge data. */
    fun isCurrentForPurge(snapshot: MediaSnapshotValue): Boolean = false
}
