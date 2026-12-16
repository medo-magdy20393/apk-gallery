package com.apkgallery.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaAnalysisDao {
    @Query("SELECT * FROM media_analysis")
    fun observeAll(): Flow<List<MediaAnalysisEntity>>

    @Query("SELECT * FROM media_analysis")
    suspend fun readAll(): List<MediaAnalysisEntity>

    @Upsert
    suspend fun upsert(analysis: MediaAnalysisEntity)

    @Upsert
    suspend fun upsertAll(analyses: List<MediaAnalysisEntity>)

    @Query("SELECT * FROM media_analysis WHERE mediaStoreId = :mediaStoreId AND isVideo = :isVideo")
    suspend fun get(mediaStoreId: Long, isVideo: Boolean): MediaAnalysisEntity?

    @Query("DELETE FROM media_analysis WHERE mediaStoreId = :mediaStoreId AND isVideo = :isVideo")
    suspend fun delete(mediaStoreId: Long, isVideo: Boolean)

    @Query("DELETE FROM media_analysis")
    suspend fun clear()
}
