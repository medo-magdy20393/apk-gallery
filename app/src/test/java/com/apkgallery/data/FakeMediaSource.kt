package com.apkgallery.data

import com.apkgallery.domain.MediaItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeMediaSource : MediaSource {

    private val mediaItems = mutableListOf<MediaItem>()
    private val noMediaBuckets = mutableSetOf<String>()
    private val _mediaItemsFlow = MutableStateFlow<List<MediaItem>>(emptyList())

    fun addItems(vararg items: MediaItem) {
        mediaItems.addAll(items)
        emitFiltered()
    }

    fun addNoMediaFolder(bucketId: String) {
        noMediaBuckets.add(bucketId)
        emitFiltered()
    }

    fun clear() {
        mediaItems.clear()
        noMediaBuckets.clear()
        emitFiltered()
    }

    private fun emitFiltered() {
        _mediaItemsFlow.value = mediaItems.filter { it.bucketId !in noMediaBuckets }
    }

    override suspend fun getMediaItems(): List<MediaItem> {
        return mediaItems.filter { it.bucketId !in noMediaBuckets }
    }

    override fun observeMediaItems(): Flow<List<MediaItem>> = _mediaItemsFlow.asStateFlow()
}
