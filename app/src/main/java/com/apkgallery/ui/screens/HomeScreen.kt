package com.apkgallery.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apkgallery.data.FavouritesSource
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.data.MediaSource
import com.apkgallery.data.currentMediaAccess
import com.apkgallery.domain.MediaAccess
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    mediaSource: MediaSource,
    favouritesSource: FavouritesSource,
    ignoredFoldersSource: IgnoredFoldersSource,
    onAlbumClick: (String) -> Unit,
    onFavouritesClick: () -> Unit,
    onShowIgnoredFolders: () -> Unit,
    mediaAccess: MediaAccess = MediaAccess.Full,
    onManageMediaAccess: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModelFactory(
            mediaSource,
            favouritesSource,
            ignoredFoldersSource,
            mediaAccessProvider = { currentMediaAccess(context) },
        ),
    )

    val albums by viewModel.albums.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val favouritesSection by viewModel.favouritesSection.collectAsState()

    val scope = rememberCoroutineScope()

    when {
        isLoading -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        albums.isEmpty() && favouritesSection.favouritedItems.isEmpty() &&
            mediaAccess != MediaAccess.PhotosOnly && mediaAccess != MediaAccess.SelectedPhotos -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No albums found",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        else -> {
            HomeGrid(
                favouritesSection = favouritesSection,
                albums = albums,
                onFavouritesClick = onFavouritesClick,
                onAlbumClick = { album -> onAlbumClick(album.bucketId) },
                onIgnoreFolder = { bucketId ->
                    scope.launch {
                        ignoredFoldersSource.ignore(bucketId)
                    }
                },
                onShowIgnoredFolders = onShowIgnoredFolders,
                mediaAccess = mediaAccess,
                onManageMediaAccess = onManageMediaAccess,
                modifier = modifier,
            )
        }
    }
}
