package com.apkgallery.data

import com.apkgallery.data.local.FavouriteDao
import com.apkgallery.data.local.FavouriteEntity
import com.apkgallery.domain.Favourite
import com.apkgallery.domain.FavouriteKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomFavouritesSource(
    private val favouriteDao: FavouriteDao,
) : FavouritesSource {

    override fun observeFavourites(): Flow<List<Favourite>> {
        return favouriteDao.observeAll().map { entities ->
            entities.map { it.toFavourite() }
        }
    }

    override suspend fun toggle(key: FavouriteKey) {
        val compositeKey = compositeKey(key)
        if (favouriteDao.exists(compositeKey)) {
            favouriteDao.delete(compositeKey)
        } else {
            favouriteDao.insert(
                FavouriteEntity(
                    compositeKey = compositeKey,
                    mediaStoreId = key.mediaStoreId,
                    isVideo = key.isVideo,
                    favouritedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    override suspend fun remove(keys: Collection<FavouriteKey>) {
        keys.forEach { favouriteDao.delete(compositeKey(it)) }
    }
}

internal fun compositeKey(key: FavouriteKey): String = "${key.mediaStoreId}_${key.isVideo}"

internal fun FavouriteEntity.toFavourite(): Favourite = Favourite(
    key = FavouriteKey(mediaStoreId, isVideo),
    favouritedAt = favouritedAt,
)
