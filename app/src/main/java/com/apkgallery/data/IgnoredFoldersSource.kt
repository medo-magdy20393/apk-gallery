package com.apkgallery.data

import kotlinx.coroutines.flow.Flow

interface IgnoredFoldersSource {
    fun observeIgnoredBucketIds(): Flow<Set<String>>
    suspend fun ignore(bucketId: String)
    suspend fun unignore(bucketId: String)
}
