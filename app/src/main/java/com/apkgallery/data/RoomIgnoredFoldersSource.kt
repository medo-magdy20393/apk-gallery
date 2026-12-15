package com.apkgallery.data

import com.apkgallery.data.local.IgnoredFolderDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomIgnoredFoldersSource(
    private val ignoredFolderDao: IgnoredFolderDao,
) : IgnoredFoldersSource {

    override fun observeIgnoredBucketIds(): Flow<Set<String>> {
        return ignoredFolderDao.observeAll().map { it.toSet() }
    }

    override suspend fun ignore(bucketId: String) {
        ignoredFolderDao.insert(bucketId)
    }

    override suspend fun unignore(bucketId: String) {
        ignoredFolderDao.delete(bucketId)
    }
}
