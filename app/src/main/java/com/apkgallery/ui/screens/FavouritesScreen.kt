package com.apkgallery.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.apkgallery.data.FavouritesSource
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.data.MediaSource
import com.apkgallery.data.SettingsSource
import com.apkgallery.domain.FavouritesSectionUseCase
import com.apkgallery.domain.VisibilityUseCase
import com.apkgallery.ui.components.MediaGridContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavouritesScreen(
    mediaSource: MediaSource,
    favouritesSource: FavouritesSource,
    settingsSource: SettingsSource? = null,
    ignoredFoldersSource: IgnoredFoldersSource,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allItems by mediaSource.observeMediaItems().collectAsState(initial = emptyList())
    val favourites by favouritesSource.observeFavourites().collectAsState(initial = emptyList())
    val ignoredBucketIds by ignoredFoldersSource.observeIgnoredBucketIds().collectAsState(initial = emptySet())

    val result = remember(allItems, favourites, ignoredBucketIds) {
        FavouritesSectionUseCase.compute(
            VisibilityUseCase.visibleItems(
                items = allItems,
                ignoredBucketIds = ignoredBucketIds,
                lockedBucketIds = emptySet(),
                isUnlocked = false,
            ),
            favourites,
        )
    }

    if (result.favouritedItems.isEmpty()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Favourites") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                            )
                        }
                    },
                )
            },
            modifier = modifier,
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No Favourites yet",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    } else {
        MediaGridContent(
            title = "Favourites",
            items = result.favouritedItems,
            favouritesSource = favouritesSource,
            settingsSource = settingsSource,
            mediaSource = mediaSource,
            onBack = onBack,
            modifier = modifier,
        )
    }
}
