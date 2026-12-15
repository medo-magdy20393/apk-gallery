package com.apkgallery.domain

data class Album(
    val name: String,
    val bucketId: String,
    val itemCount: Int,
    val cover: MediaItem,
    val lastModified: Long,
)
