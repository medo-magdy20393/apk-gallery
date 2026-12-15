package com.apkgallery.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.apkgallery.domain.Album
import com.apkgallery.domain.FavouritesSectionResult
import com.apkgallery.domain.MediaAccess

@Composable
internal fun HomeGrid(
    favouritesSection: FavouritesSectionResult,
    albums: List<Album>,
    onFavouritesClick: () -> Unit,
    onAlbumClick: (Album) -> Unit,
    onIgnoreFolder: (String) -> Unit,
    onShowIgnoredFolders: () -> Unit,
    mediaAccess: MediaAccess = MediaAccess.Full,
    onManageMediaAccess: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var expandedMenuBucketId by remember { mutableStateOf<String?>(null) }
    var dismissed by rememberSaveable { mutableStateOf(false) }
    var lastAccess by rememberSaveable { mutableStateOf(mediaAccess.name) }
    LaunchedEffect(mediaAccess) {
        if (lastAccess != mediaAccess.name) {
            dismissed = false
            lastAccess = mediaAccess.name
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        if (!dismissed && (mediaAccess == MediaAccess.PhotosOnly || mediaAccess == MediaAccess.SelectedPhotos)) {
            item(key = "media_access_banner") {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(if (mediaAccess == MediaAccess.PhotosOnly) "Videos are hidden. Allow video access to see them." else "Only your selected photos and videos are visible.")
                    TextButton(onClick = onManageMediaAccess) { Text("Manage") }
                    TextButton(onClick = { dismissed = true }) { Text("Dismiss") }
                }
            }
        }
        item(key = "favourites_card") {
            FavouritesCard(
                result = favouritesSection,
                onClick = onFavouritesClick,
            )
        }
        item(key = "ignored_folders_entry") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                IconButton(onClick = onShowIgnoredFolders) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Ignored folders")
                }
            }
        }
        items(albums, key = { it.bucketId }) { album ->
            AlbumCard(
                album = album,
                onClick = { onAlbumClick(album) },
                onLongClick = { expandedMenuBucketId = album.bucketId },
                expandedMenu = expandedMenuBucketId == album.bucketId,
                onDismissMenu = { expandedMenuBucketId = null },
                onIgnoreFolder = { onIgnoreFolder(album.bucketId) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FavouritesCard(
    result: FavouritesSectionResult,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick),
    ) {
        Box {
            if (result.cover != null) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(result.cover.uri)
                        .size(600)
                        .build(),
                    contentDescription = "Favourites cover",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = Color(0xFFE53935),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                    )
                }
            }

            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = "Favourites section",
                tint = Color(0xFFE53935),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .fillMaxWidth(0.25f)
                    .aspectRatio(1f),
            )
        }

        Text(
            text = "Favourites",
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )

        Text(
            text = "${result.favouritedItems.size} items",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumCard(
    album: Album,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    expandedMenu: Boolean,
    onDismissMenu: () -> Unit,
    onIgnoreFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        ) {
            Column {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(album.cover.uri)
                        .size(600)
                        .build(),
                    contentDescription = album.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    contentScale = ContentScale.Crop,
                )

                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )

                Text(
                    text = "${album.itemCount} items",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }

        DropdownMenu(
            expanded = expandedMenu,
            onDismissRequest = onDismissMenu,
        ) {
            DropdownMenuItem(
                text = { Text("Ignore folder") },
                onClick = {
                    onIgnoreFolder()
                    onDismissMenu()
                },
            )
        }
    }
}
