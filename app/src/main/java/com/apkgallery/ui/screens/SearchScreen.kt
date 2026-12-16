package com.apkgallery.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.apkgallery.data.FavouritesSource
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.data.MediaSource
import com.apkgallery.data.SettingsSource
import com.apkgallery.domain.Album
import com.apkgallery.domain.SearchUseCase
import com.apkgallery.domain.VisibilityUseCase
import com.apkgallery.ui.components.MediaGridContent
import kotlinx.coroutines.flow.combine

@Composable
fun SearchScreen(
    mediaSource: MediaSource,
    favouritesSource: FavouritesSource,
    ignoredFoldersSource: IgnoredFoldersSource,
    onBack: () -> Unit,
    onAlbumClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    settingsSource: SettingsSource? = null,
) {
    // Saved so the query and its results survive rotation.
    var query by rememberSaveable { mutableStateOf("") }

    // Search only what is already visible: a replayed media snapshot can arrive
    // before the stored Ignore List, so both flows are combined and nothing is
    // searchable until each has emitted at least once.
    val visibleItemsFlow = remember(mediaSource, ignoredFoldersSource) {
        combine(
            mediaSource.observeMediaItems(),
            ignoredFoldersSource.observeIgnoredBucketIds(),
        ) { items, ignoredBucketIds ->
            VisibilityUseCase.visibleItems(
                items = items,
                ignoredBucketIds = ignoredBucketIds,
                lockedBucketIds = emptySet(),
                isUnlocked = false,
            )
        }
    }
    val visibleItems by visibleItemsFlow.collectAsState(initial = null)

    val referenceNow = remember { System.currentTimeMillis() }
    // Normalised names are computed once per visible item list, not per keystroke.
    val index = remember(visibleItems) { visibleItems?.let { SearchUseCase.index(it) } }
    val results = remember(index, query, referenceNow) {
        index?.let { SearchUseCase.search(it, query, referenceNow) }
    }

    // The grid is the whole screen, so the viewer it opens covers it exactly as
    // it does for an Album. All search chrome lives in the grid's browsing
    // header and disappears with it behind the viewer or multi-select.
    MediaGridContent(
        title = if (results?.items.isNullOrEmpty()) "" else "Results for “$query”",
        items = results?.items.orEmpty(),
        favouritesSource = favouritesSource,
        settingsSource = settingsSource,
        mediaSource = mediaSource,
        onBack = onBack,
        embedded = true,
        modifier = modifier,
        header = {
            SearchHeader(
                query = query,
                onQueryChange = { query = it },
                onBack = onBack,
                albums = results?.albums.orEmpty(),
                onAlbumClick = onAlbumClick,
            )
        },
        emptyContent = {
            when {
                query.isBlank() -> SearchEmptyState()
                results == null -> SearchLoading()
                results.albums.isEmpty() -> SearchNoResults(query = query)
                // Only Albums matched: the chips in the header are the results.
                else -> Unit
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    albums: List<Album>,
    onAlbumClick: (String) -> Unit,
) {
    Column {
        TopAppBar(
            title = { Text("Search") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
            },
            // The grid already applies the window insets around its content.
            windowInsets = WindowInsets(0),
        )
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("search_field"),
            placeholder = { Text("Albums, file names or dates") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            } else null,
        )
        if (albums.isNotEmpty()) {
            AlbumChips(albums = albums, onAlbumClick = onAlbumClick)
        }
    }
}

@Composable
private fun AlbumChips(
    albums: List<Album>,
    onAlbumClick: (String) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(albums, key = { it.bucketId }) { album ->
            AssistChip(
                onClick = { onAlbumClick(album.bucketId) },
                label = { Text(album.name) },
            )
        }
    }
}

@Composable
private fun SearchLoading() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("search_loading"),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun SearchEmptyState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Search your gallery",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Find Albums by name, Media Items by file name, or items by the date they were added.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        SearchExamples()
    }
}

@Composable
private fun SearchNoResults(query: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "No results for “$query”",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Try an Album or file name, or a date:",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        SearchExamples()
    }
}

@Composable
private fun SearchExamples() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Try:",
            style = MaterialTheme.typography.labelLarge,
        )
        ExampleRow("Album or file name — cafe finds Café")
        ExampleRow("A year — 2024")
        ExampleRow("A month — March 2024")
        ExampleRow("A day — 16 December 2026 or 16/12/2026")
        ExampleRow("A relative day — today or yesterday")
    }
}

@Composable
private fun ExampleRow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
