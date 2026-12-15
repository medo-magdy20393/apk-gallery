package com.apkgallery.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favourites")
data class FavouriteEntity(
    @PrimaryKey
    val compositeKey: String,
    val mediaStoreId: Long,
    val isVideo: Boolean,
    val favouritedAt: Long = 0L,
)
