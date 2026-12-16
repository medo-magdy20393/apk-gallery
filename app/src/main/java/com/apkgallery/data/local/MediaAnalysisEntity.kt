package com.apkgallery.data.local

import androidx.room.Entity

@Entity(
    tableName = "media_analysis",
    primaryKeys = ["mediaStoreId", "isVideo"],
)
data class MediaAnalysisEntity(
    val mediaStoreId: Long,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val dateModified: Long,
    val contentHash: String?,
    val perceptualHash: Long?,
    val topics: String?,
)
