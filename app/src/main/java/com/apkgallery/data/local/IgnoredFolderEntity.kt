package com.apkgallery.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ignored_folders")
data class IgnoredFolderEntity(
    @PrimaryKey
    val bucketId: String,
)
