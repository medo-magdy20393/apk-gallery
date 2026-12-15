package com.apkgallery.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apkgallery.data.FavouritesSource
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.data.MediaSource
import com.apkgallery.domain.Album
import com.apkgallery.domain.AlbumsUseCase
import com.apkgallery.domain.FavouritesSectionResult
import com.apkgallery.domain.FavouritesSectionUseCase
import com.apkgallery.domain.MediaAccess
import com.apkgallery.domain.StaleFavouritePolicy
import com.apkgallery.domain.VisibilityUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class HomeViewModel(
    private val mediaSource: MediaSource,
    private val favouritesSource: FavouritesSource,
    private val ignoredFoldersSource: IgnoredFoldersSource,
    private val mediaAccessProvider: () -> MediaAccess = { MediaAccess.None },
) : ViewModel() {

    private val _albums = MutableStateFlow<List<Album>>(emptyList())
    val albums: StateFlow<List<Album>> = _albums.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _favouritesSection = MutableStateFlow(FavouritesSectionResult(emptyList(), null, emptySet()))
    val favouritesSection: StateFlow<FavouritesSectionResult> = _favouritesSection.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                mediaSource.observeMediaSnapshots(),
                favouritesSource.observeFavourites(),
                ignoredFoldersSource.observeIgnoredBucketIds(),
            ) { items, favourites, ignoredBucketIds -> Triple(items, favourites, ignoredBucketIds) }
                .catch {
                    _albums.value = emptyList()
                    _favouritesSection.value = FavouritesSectionResult(emptyList(), null, emptySet())
                    _isLoading.value = false
                }
                .collect { (snapshot, favourites, ignoredBucketIds) ->
                    val items = snapshot.items
                    val filteredItems = VisibilityUseCase.visibleItems(
                        items = items,
                        ignoredBucketIds = ignoredBucketIds,
                        lockedBucketIds = emptySet(),
                        isUnlocked = false,
                    )
                    _albums.value = AlbumsUseCase.deriveAlbums(filteredItems)
                    _isLoading.value = false

                    val result = FavouritesSectionUseCase.compute(filteredItems, favourites)
                    _favouritesSection.value = result

                    // Stale check runs against ALL items: favourites in ignored
                    // folders are hidden, not stale, and must not be purged.
                    val staleCheck = FavouritesSectionUseCase.compute(items, favourites)
                    if (snapshot.completeFullVisibility && mediaSource.isCurrentForPurge(snapshot) &&
                        StaleFavouritePolicy.shouldPurge(mediaAccessProvider(), emptySet()) &&
                        staleCheck.staleKeys.isNotEmpty()
                    ) {
                        favouritesSource.remove(staleCheck.staleKeys)
                    }
                }
        }
    }
}

class HomeViewModelFactory(
    private val mediaSource: MediaSource,
    private val favouritesSource: FavouritesSource,
    private val ignoredFoldersSource: IgnoredFoldersSource,
    private val mediaAccessProvider: () -> MediaAccess = { MediaAccess.None },
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
            return HomeViewModel(mediaSource, favouritesSource, ignoredFoldersSource, mediaAccessProvider) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
