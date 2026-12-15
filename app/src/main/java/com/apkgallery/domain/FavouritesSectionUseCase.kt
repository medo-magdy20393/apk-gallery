package com.apkgallery.domain

data class FavouritesSectionResult(
    val favouritedItems: List<MediaItem>,
    val cover: MediaItem?,
    val staleKeys: Set<FavouriteKey>,
)

object FavouritesSectionUseCase {

    fun compute(
        items: List<MediaItem>,
        favourites: List<Favourite>,
    ): FavouritesSectionResult {
        val favouritesByKey = favourites.associate { it.key to it.favouritedAt }

        val favouritedItems = items.filter { item ->
            item.toFavouriteKey() in favouritesByKey
        }

        val existingKeys = items.map { it.toFavouriteKey() }.toSet()
        val staleKeys = favouritesByKey.keys - existingKeys

        val cover = if (favouritedItems.isEmpty()) {
            null
        } else {
            favouritedItems.maxBy { item ->
                favouritesByKey[item.toFavouriteKey()] ?: 0L
            }
        }

        return FavouritesSectionResult(
            favouritedItems = favouritedItems,
            cover = cover,
            staleKeys = staleKeys,
        )
    }
}
