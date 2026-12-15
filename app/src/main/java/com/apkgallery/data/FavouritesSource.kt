package com.apkgallery.data

import com.apkgallery.domain.Favourite
import com.apkgallery.domain.FavouriteKey
import kotlinx.coroutines.flow.Flow

interface FavouritesSource {
    fun observeFavourites(): Flow<List<Favourite>>
    suspend fun toggle(key: FavouriteKey)
    suspend fun remove(keys: Collection<FavouriteKey>)
}
