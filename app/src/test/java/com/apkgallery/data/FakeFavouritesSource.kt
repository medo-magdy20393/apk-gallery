package com.apkgallery.data

import com.apkgallery.domain.Favourite
import com.apkgallery.domain.FavouriteKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class FakeFavouritesSource : FavouritesSource {

    private val _favourites = MutableStateFlow<Map<FavouriteKey, Long>>(emptyMap())

    var nextTimestamp: Long = 1L

    override fun observeFavourites(): Flow<List<Favourite>> = _favourites.map { map ->
        map.map { (key, ts) -> Favourite(key, ts) }
    }

    override suspend fun toggle(key: FavouriteKey) {
        val current = _favourites.value.toMutableMap()
        if (current.containsKey(key)) {
            current.remove(key)
        } else {
            current[key] = nextTimestamp
            nextTimestamp++
        }
        _favourites.value = current
    }

    override suspend fun remove(keys: Collection<FavouriteKey>) {
        val current = _favourites.value.toMutableMap()
        keys.forEach { current.remove(it) }
        _favourites.value = current
    }
}
