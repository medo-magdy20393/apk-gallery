package com.apkgallery.data

import androidx.room.withTransaction
import com.apkgallery.data.local.GalleryDatabase
import com.apkgallery.data.local.MediaAnalysisEntity
import com.apkgallery.domain.FavouriteKey
import com.apkgallery.domain.MediaAnalysisRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomMediaAnalysisSource(private val database: GalleryDatabase) : MediaAnalysisSource {
    private val dao = database.mediaAnalysisDao()

    override fun observe(): Flow<List<MediaAnalysisRecord>> = dao.observeAll().map { rows -> rows.map { it.toRecord() } }

    override suspend fun read(): List<MediaAnalysisRecord> = dao.readAll().map { it.toRecord() }

    override suspend fun upsert(record: MediaAnalysisRecord) {
        dao.upsert(record.toEntity())
    }

    override suspend fun retainOnly(keys: Set<FavouriteKey>) {
        database.withTransaction {
            dao.readAll().forEach { row ->
                if (FavouriteKey(row.mediaStoreId, row.isVideo) !in keys) {
                    dao.delete(row.mediaStoreId, row.isVideo)
                }
            }
        }
    }

    override suspend fun clear() = dao.clear()

    private fun MediaAnalysisEntity.toRecord() = MediaAnalysisRecord(
        FavouriteKey(mediaStoreId, isVideo), sizeBytes, dateModified, contentHash, perceptualHash, topics,
    )

    private fun MediaAnalysisRecord.toEntity() = MediaAnalysisEntity(
        key.mediaStoreId, key.isVideo, sizeBytes, dateModified, contentHash, perceptualHash, topics,
    )
}
