package com.apkgallery.data.local

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface IgnoredFolderDao {
    @Query("SELECT bucketId FROM ignored_folders")
    fun observeAll(): Flow<List<String>>

    @Query("INSERT OR REPLACE INTO ignored_folders (bucketId) VALUES (:bucketId)")
    suspend fun insert(bucketId: String)

    @Query("DELETE FROM ignored_folders WHERE bucketId = :bucketId")
    suspend fun delete(bucketId: String)
}
