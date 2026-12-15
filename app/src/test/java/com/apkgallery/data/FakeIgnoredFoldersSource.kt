package com.apkgallery.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeIgnoredFoldersSource : IgnoredFoldersSource {

    private val _ignored = MutableStateFlow<Set<String>>(emptySet())

    override fun observeIgnoredBucketIds(): Flow<Set<String>> = _ignored.asStateFlow()

    override suspend fun ignore(bucketId: String) {
        _ignored.value = _ignored.value + bucketId
    }

    override suspend fun unignore(bucketId: String) {
        _ignored.value = _ignored.value - bucketId
    }
}
