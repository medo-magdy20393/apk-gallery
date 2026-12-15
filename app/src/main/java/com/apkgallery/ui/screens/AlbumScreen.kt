package com.apkgallery.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.apkgallery.data.FavouritesSource
import com.apkgallery.data.MediaSource
import com.apkgallery.data.SettingsSource
import com.apkgallery.ui.components.MediaGridContent

@Composable
fun AlbumScreen(
    bucketId: String,
    mediaSource: MediaSource,
    favouritesSource: FavouritesSource,
    settingsSource: SettingsSource? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allItems by mediaSource.observeMediaItems().collectAsState(initial = emptyList())
    val albumItems = remember(allItems, bucketId) { allItems.filter { it.bucketId == bucketId } }
    val title = remember(albumItems) { albumItems.firstOrNull()?.bucketDisplayName ?: bucketId }

    var hasLoadedNonEmpty by remember { mutableStateOf(false) }

    LaunchedEffect(albumItems) {
        if (albumItems.isNotEmpty()) {
            hasLoadedNonEmpty = true
        } else if (hasLoadedNonEmpty) {
            onBack()
        }
    }

    MediaGridContent(
        title = title,
        items = albumItems,
        favouritesSource = favouritesSource,
        settingsSource = settingsSource,
        mediaSource = mediaSource,
        onBack = onBack,
        modifier = modifier,
    )
}
