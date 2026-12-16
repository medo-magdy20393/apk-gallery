package com.apkgallery.data

import com.apkgallery.domain.FavouriteKey
import com.apkgallery.domain.MediaAnalysisRecord
import kotlinx.coroutines.flow.Flow

interface MediaAnalysisSource {
    fun observe(): Flow<List<MediaAnalysisRecord>>
    suspend fun read(): List<MediaAnalysisRecord>
    suspend fun upsert(record: MediaAnalysisRecord)
    /** The keys must be a trusted, complete snapshot of currently existing media. */
    suspend fun retainOnly(keys: Set<FavouriteKey>)
    suspend fun clear()
}
