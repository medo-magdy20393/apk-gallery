package com.apkgallery.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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

@OptIn(ExperimentalMaterial3Api::class)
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
    onSearchClick: () -> Unit = {},
    onShowCleanup: (() -> Unit)? = null,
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
    var showMoreMenu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Gallery") },
                actions = {
                    IconButton(onClick = onSearchClick) {
                        Icon(Icons.Filled.Search, contentDescription = "Search")
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Ignored folders") },
                                onClick = {
                                    showMoreMenu = false
                                    onShowIgnoredFolders()
                                },
                            )
                            if (onShowCleanup != null) {
                                DropdownMenuItem(
                                    text = { Text("Cleanup") },
                                    onClick = {
                                        showMoreMenu = false
                                        onShowCleanup()
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        modifier = modifier,
    ) { paddingValues ->
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            albums.isEmpty() && favouritesSection.favouritedItems.isEmpty() &&
                mediaAccess != MediaAccess.PhotosOnly && mediaAccess != MediaAccess.SelectedPhotos -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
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
                    mediaAccess = mediaAccess,
                    onManageMediaAccess = onManageMediaAccess,
                    modifier = Modifier.padding(paddingValues),
                )
            }
        }
    }
}
