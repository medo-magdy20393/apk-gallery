package com.apkgallery.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.apkgallery.data.FavouritesSource
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.data.MediaAnalysisSource
import com.apkgallery.data.MediaSource
import com.apkgallery.domain.CleanupSummary
import com.apkgallery.domain.CleanupSuggestions
import com.apkgallery.domain.CleanupUseCase
import com.apkgallery.domain.DuplicateGroup
import com.apkgallery.domain.FavouriteKey
import com.apkgallery.domain.MediaAccess
import com.apkgallery.domain.MediaAnalysisRecord
import com.apkgallery.domain.MediaDetailsFormatter
import com.apkgallery.domain.MediaItem
import com.apkgallery.domain.SimilarGroup
import com.apkgallery.domain.VisibilityUseCase
import com.apkgallery.domain.isCompleteFor
import com.apkgallery.domain.toFavouriteKey
import com.apkgallery.ui.components.MultiSelectState
import com.apkgallery.ui.components.galleryMediaActions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Cleanup: the summary of counts and reclaimable space, then one collapsible
 * card per category (duplicates, similar groups, large videos, screenshots).
 * Suggestions cover only the media the user can currently see — limited
 * access grants and ignored folders are filtered out before anything is
 * suggested or selectable. Reviewing happens here; trashing always goes
 * through the one media-actions owner and Android's own consent dialog.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun CleanupScreen(
    mediaSource: MediaSource,
    favouritesSource: FavouritesSource,
    ignoredFoldersSource: IgnoredFoldersSource,
    analysisSource: MediaAnalysisSource,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onStartOver: suspend () -> Unit,
    mediaAccess: MediaAccess = MediaAccess.Full,
    onManageMediaAccess: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // A replayed media snapshot can arrive before the stored Ignore List, so
    // both flows are combined and nothing is suggested or selectable until
    // each has emitted at least once — the SearchScreen pattern.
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
    val rawVisibleItems by visibleItemsFlow.collectAsState(initial = null)
    // Filtered here, at the edge, so an access narrowing re-filters the held
    // snapshot in the same frame the new access arrives — even while a
    // snapshot cached under a previous Full grant is still being replayed.
    val visibleItems = remember(rawVisibleItems, mediaAccess) {
        rawVisibleItems?.withoutVideosHiddenByAccess(mediaAccess)
    }
    val records by analysisSource.observe().collectAsState(initial = emptyList())
    val favourites by favouritesSource.observeFavourites().collectAsState(initial = emptyList())
    val favouriteKeys = remember(favourites) { favourites.map { it.key }.toSet() }

    val model = remember(visibleItems, records) {
        visibleItems?.let { items -> buildCleanupModel(items, records) }
    }

    // The analysis starts on the first visit (ticket 21); nothing runs as a
    // surprise. Starting over rebuilds it, reusing the exact cancellation
    // semantics the analysis screen has always had.
    LaunchedEffect(Unit) { onStart() }
    val scope = rememberCoroutineScope()
    var startingOver by remember { mutableStateOf(false) }
    var startOverError by remember { mutableStateOf<String?>(null) }
    val startOver: () -> Unit = startOver@{
        if (startingOver) return@startOver
        startingOver = true
        startOverError = null
        scope.launch {
            try {
                onStartOver()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                startOverError = failure.message ?: "Could not start over."
            } finally {
                startingOver = false
            }
        }
    }

    // Selection reuses the shared multi-select state; Trash goes through the
    // single media-actions owner, which prefers the root consent launcher.
    var multiSelectState by remember { mutableStateOf(MultiSelectState()) }
    val mediaActions = galleryMediaActions(favouritesSource)
    val selectedItems = remember(visibleItems, multiSelectState.selectedKeys) {
        visibleItems?.filter { it.toFavouriteKey() in multiSelectState.selectedKeys }.orEmpty()
    }
    // Selection follows visibility: a key that is no longer visible (folder
    // ignored, item gone, access narrowed) is dropped at once, so the count
    // and Trash describe only the current visible media and a hidden item's
    // selection cannot reappear when the item becomes visible again.
    LaunchedEffect(visibleItems) {
        val visibleKeys = visibleItems?.map { it.toFavouriteKey() }.orEmpty().toSet()
        val stale = multiSelectState.selectedKeys - visibleKeys
        if (stale.isNotEmpty()) {
            multiSelectState = multiSelectState.copy(
                selectedKeys = multiSelectState.selectedKeys - stale,
            )
        }
    }
    val toggleItem: (MediaItem) -> Unit = { item ->
        val key = item.toFavouriteKey()
        multiSelectState = if (multiSelectState.isSelecting) {
            multiSelectState.toggle(key)
        } else {
            multiSelectState.startSelect(key)
        }
    }
    val isSelected: (MediaItem) -> Boolean = { item ->
        item.toFavouriteKey() in multiSelectState.selectedKeys
    }
    BackHandler(enabled = multiSelectState.isSelecting) {
        multiSelectState = multiSelectState.clear()
    }

    var duplicatesExpanded by rememberSaveable { mutableStateOf(true) }
    var similarExpanded by rememberSaveable { mutableStateOf(true) }
    var videosExpanded by rememberSaveable { mutableStateOf(true) }
    var shotsExpanded by rememberSaveable { mutableStateOf(true) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Cleanup") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    TextButton(enabled = !startingOver, onClick = startOver) {
                        Text(if (startingOver) "Starting over…" else "Start over")
                    }
                },
            )
        },
        bottomBar = {
            if (multiSelectState.isSelecting) {
                CleanupTrashBar(
                    selectedCount = selectedItems.size,
                    canTrash = selectedItems.isNotEmpty(),
                    onTrash = {
                        val items = selectedItems
                        mediaActions.delete(items) { multiSelectState = multiSelectState.clear() }
                    },
                    onCancel = { multiSelectState = multiSelectState.clear() },
                )
            }
        },
    ) { padding ->
        val currentModel = model
        when {
            // Both sources have not emitted yet — show nothing suggested.
            currentModel == null -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            currentModel.progress.total == 0 -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text("No visible media to analyze.")
            }
            else -> {
                val suggestions = currentModel.suggestions
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    // Every item carries its own gap (below), so a category's
                    // header and rows sit flush as one card across their lazy
                    // pieces while distinct cards keep the 12dp rhythm.
                ) {
                    if (mediaAccess == MediaAccess.PhotosOnly || mediaAccess == MediaAccess.SelectedPhotos) {
                        item(key = "access_banner") {
                            Column(Modifier.padding(bottom = 12.dp)) {
                                CleanupAccessBanner(
                                    mediaAccess = mediaAccess,
                                    onManageMediaAccess = onManageMediaAccess,
                                )
                            }
                        }
                    }
                    if (!currentModel.progress.isComplete) {
                        item(key = "analysis_progress") {
                            Column(Modifier.padding(bottom = 12.dp)) {
                                Text(
                                    "${currentModel.progress.analyzed} of " +
                                        "${currentModel.progress.total} visible items analyzed",
                                )
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = {
                                        currentModel.progress.analyzed.toFloat() /
                                            currentModel.progress.total
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    startOverError?.let { message ->
                        item(key = "start_over_error") {
                            Text(
                                text = message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(bottom = 12.dp),
                            )
                        }
                    }
                    item(key = "summary") {
                        Column(Modifier.padding(bottom = 12.dp)) {
                            CleanupSummarySection(
                                summary = currentModel.summary,
                                analysisComplete = currentModel.progress.isComplete,
                            )
                        }
                    }
                    if (suggestions.duplicateGroups.isNotEmpty()) {
                        item(key = "card:duplicates", contentType = "cleanup-category-header") {
                            CleanupCategoryCard(
                                modifier = Modifier.padding(
                                    bottom = if (duplicatesExpanded) 12.dp else 0.dp,
                                ),
                                title = "Duplicates",
                                subtitle = cleanupCountLabel(
                                    suggestions.duplicateGroups.size, "group", "groups",
                                ) + " · reclaim " +
                                    MediaDetailsFormatter.formatSize(
                                        suggestions.duplicateGroups.sumOf { it.reclaimableBytes },
                                    ),
                                expanded = duplicatesExpanded,
                                onToggle = { duplicatesExpanded = !duplicatesExpanded },
                            )
                        }
                        if (duplicatesExpanded) {
                            val lastIndex = suggestions.duplicateGroups.lastIndex
                            suggestions.duplicateGroups.forEachIndexed { index, group ->
                                item(
                                    key = "duplicate:${group.keeper.id}:${group.keeper.isVideo}",
                                    contentType = "cleanup-category-row",
                                ) {
                                    CleanupCardPiece(
                                        topDivider = index > 0,
                                        isLast = index == lastIndex,
                                    ) {
                                        DuplicateGroupSection(
                                            group = group,
                                            favouriteKeys = favouriteKeys,
                                            isSelected = isSelected,
                                            onToggleItem = toggleItem,
                                            onSelectOthers = {
                                                // Selecting the copies always deselects this
                                                // group's keeper, even if the keeper was picked
                                                // first here or selected through another
                                                // category; selections outside the group stay.
                                                val keeperKey = group.keeper.toFavouriteKey()
                                                val others = group.items
                                                    .filterNot { it == group.keeper }
                                                    .map { it.toFavouriteKey() }
                                                    .toSet()
                                                multiSelectState = multiSelectState.selectAll(
                                                    (multiSelectState.selectedKeys - keeperKey) +
                                                        others,
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (suggestions.similarGroups.isNotEmpty()) {
                        item(key = "card:similar", contentType = "cleanup-category-header") {
                            CleanupCategoryCard(
                                modifier = Modifier.padding(
                                    bottom = if (similarExpanded) 12.dp else 0.dp,
                                ),
                                title = "Similar",
                                subtitle = cleanupCountLabel(
                                    suggestions.similarGroups.size, "group", "groups",
                                ) ?: "No groups",
                                expanded = similarExpanded,
                                onToggle = { similarExpanded = !similarExpanded },
                                note = "Nothing is pre-selected — review the burst and pick the shots to remove.",
                            )
                        }
                        if (similarExpanded) {
                            val lastIndex = suggestions.similarGroups.lastIndex
                            suggestions.similarGroups.forEachIndexed { index, group ->
                                item(
                                    key = "similar:${group.items.first().id}:${group.items.first().isVideo}",
                                    contentType = "cleanup-category-row",
                                ) {
                                    CleanupCardPiece(
                                        topDivider = index > 0,
                                        isLast = index == lastIndex,
                                    ) {
                                        SimilarGroupSection(
                                            group = group,
                                            favouriteKeys = favouriteKeys,
                                            isSelected = isSelected,
                                            onToggleItem = toggleItem,
                                            onSelectGroup = {
                                                val keys = group.items.map { it.toFavouriteKey() }.toSet()
                                                multiSelectState = multiSelectState.selectAll(
                                                    multiSelectState.selectedKeys + keys,
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (suggestions.largeVideos.isNotEmpty()) {
                        item(key = "card:videos", contentType = "cleanup-category-header") {
                            CleanupCategoryCard(
                                modifier = Modifier.padding(
                                    bottom = if (videosExpanded) 12.dp else 0.dp,
                                ),
                                title = "Large videos",
                                subtitle = cleanupCountLabel(
                                    suggestions.largeVideos.size, "video", "videos",
                                ) + " · " + MediaDetailsFormatter.formatSize(
                                    suggestions.largeVideos.sumOf { it.sizeBytes },
                                ),
                                expanded = videosExpanded,
                                onToggle = { videosExpanded = !videosExpanded },
                            )
                        }
                        if (videosExpanded) {
                            val lastIndex = suggestions.largeVideos.lastIndex
                            suggestions.largeVideos.forEachIndexed { index, video ->
                                item(
                                    key = "video:${video.id}:${video.isVideo}",
                                    contentType = "cleanup-category-row",
                                ) {
                                    CleanupCardPiece(isLast = index == lastIndex) {
                                        CleanupItemRow(
                                            item = video,
                                            isFavourite = video.toFavouriteKey() in favouriteKeys,
                                            isSelected = isSelected(video),
                                            onClick = { toggleItem(video) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (suggestions.screenshots.isNotEmpty()) {
                        item(key = "card:shots", contentType = "cleanup-category-header") {
                            CleanupCategoryCard(
                                modifier = Modifier.padding(
                                    bottom = if (shotsExpanded) 12.dp else 0.dp,
                                ),
                                title = "Screenshots",
                                subtitle = cleanupCountLabel(
                                    suggestions.screenshots.size, "screenshot", "screenshots",
                                ) + " · " + MediaDetailsFormatter.formatSize(
                                    suggestions.screenshots.sumOf { it.sizeBytes },
                                ),
                                expanded = shotsExpanded,
                                onToggle = { shotsExpanded = !shotsExpanded },
                            )
                        }
                        if (shotsExpanded) {
                            val lastIndex = suggestions.screenshots.lastIndex
                            suggestions.screenshots.forEachIndexed { index, shot ->
                                item(
                                    key = "shot:${shot.id}:${shot.isVideo}",
                                    contentType = "cleanup-category-row",
                                ) {
                                    CleanupCardPiece(isLast = index == lastIndex) {
                                        CleanupItemRow(
                                            item = shot,
                                            isFavourite = shot.toFavouriteKey() in favouriteKeys,
                                            isSelected = isSelected(shot),
                                            onClick = { toggleItem(shot) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** How far the media analysis has come for the items Cleanup can see. */
private data class CleanupProgress(val analyzed: Int, val total: Int) {
    val isComplete: Boolean get() = analyzed >= total
}

/** Everything the screen derives from one visible snapshot and its records. */
private data class CleanupModel(
    val progress: CleanupProgress,
    val suggestions: CleanupSuggestions,
    val summary: CleanupSummary,
)

/**
 * PhotosOnly never shows videos: the fresh MediaStore query already skips
 * them, but a snapshot cached under a previous Full grant can replay first —
 * drop those so the replay never flashes videos back into the suggestions.
 */
private fun List<MediaItem>.withoutVideosHiddenByAccess(access: MediaAccess): List<MediaItem> =
    if (access == MediaAccess.PhotosOnly) filterNot { it.isVideo } else this

private fun buildCleanupModel(
    items: List<MediaItem>,
    records: List<MediaAnalysisRecord>,
): CleanupModel {
    // Same completion rule as the analysis worker and scheduler: a record is
    // fresh for its item and carries every hash the duplicated sizes require.
    val recordsByKey = records.associateBy { it.key }
    val sizeCounts = items.asSequence().filter { it.sizeBytes > 0 }
        .groupingBy { it.sizeBytes }.eachCount()
    val progress = CleanupProgress(
        analyzed = items.count { item ->
            recordsByKey[item.toFavouriteKey()].isCompleteFor(
                item,
                requiresContentHash = (sizeCounts[item.sizeBytes] ?: 0) > 1,
            )
        },
        total = items.size,
    )
    val suggestions = CleanupUseCase.suggest(items, records)
    return CleanupModel(
        progress = progress,
        suggestions = suggestions,
        summary = CleanupUseCase.summarize(suggestions),
    )
}

/** "1 group", "3 videos"; null when the count is zero. */
private fun cleanupCountLabel(count: Int, singular: String, plural: String): String? = when (count) {
    0 -> null
    1 -> "1 $singular"
    else -> "$count $plural"
}

private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

private fun formatDate(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(dayFormat)

// A category card is sliced into lazy pieces that share one scroll container:
// the header item, then one item per group or row. The square shapes and the
// shared card container color keep the pieces flush, and the last piece
// closes the card. Card's default corner radius (MaterialTheme.shapes.medium).
private val CleanupCardShape = RoundedCornerShape(12.dp)
private val CleanupCardTopShape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
private val CleanupCardBottomShape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)

@Composable
private fun CleanupAccessBanner(
    mediaAccess: MediaAccess,
    onManageMediaAccess: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (mediaAccess == MediaAccess.PhotosOnly) {
                "Videos are hidden. Allow video access to see them."
            } else {
                "Only your selected photos and videos are visible."
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onManageMediaAccess) { Text("Manage") }
    }
}

@Composable
private fun CleanupSummarySection(
    summary: CleanupSummary,
    analysisComplete: Boolean,
) {
    Column {
        val hasSuggestions = summary.duplicateGroups > 0 || summary.similarGroups > 0 ||
            summary.largeVideos > 0 || summary.screenshots > 0
        if (!hasSuggestions) {
            Text(
                text = if (analysisComplete) "Nothing to clean up right now." else "Analyzing your library…",
                style = MaterialTheme.typography.bodyLarge,
            )
        } else {
            Text(
                text = "Reclaimable space",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = MediaDetailsFormatter.formatSize(summary.reclaimableBytes),
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.height(4.dp))
            val counts = listOfNotNull(
                cleanupCountLabel(summary.duplicateGroups, "duplicate group", "duplicate groups"),
                cleanupCountLabel(summary.similarGroups, "similar group", "similar groups"),
                cleanupCountLabel(summary.largeVideos, "large video", "large videos"),
                cleanupCountLabel(summary.screenshots, "screenshot", "screenshots"),
            ).joinToString(" · ")
            Text(
                text = counts,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The header piece of a category card, with the collapse toggle. While the
 * card is expanded the groups and rows arrive as their own lazy items
 * directly below, so a large category only ever composes the visible rows.
 */
@Composable
private fun CleanupCategoryCard(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
) {
    Card(modifier = modifier.fillMaxWidth(), shape = if (expanded) CleanupCardTopShape else CleanupCardShape) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                )
            }
            if (expanded) {
                HorizontalDivider()
                note?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

/**
 * One content piece of an expanded category card: a duplicate or similar
 * group, or a single row. Composed only while scrolled into view. Groups
 * separate themselves with a top divider; plain rows sit flush.
 */
@Composable
private fun CleanupCardPiece(
    topDivider: Boolean = false,
    isLast: Boolean,
    content: @Composable () -> Unit,
) {
    Card(shape = if (isLast) CleanupCardBottomShape else RectangleShape) {
        Column(Modifier.padding(top = 4.dp, bottom = if (isLast) 8.dp else 0.dp)) {
            if (topDivider) HorizontalDivider()
            content()
        }
    }
}

@Composable
private fun DuplicateGroupSection(
    group: DuplicateGroup,
    favouriteKeys: Set<FavouriteKey>,
    isSelected: (MediaItem) -> Boolean,
    onToggleItem: (MediaItem) -> Unit,
    onSelectOthers: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = cleanupCountLabel(group.items.size, "copy", "copies") ?: "Empty group",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Reclaim ${MediaDetailsFormatter.formatSize(group.reclaimableBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onSelectOthers) { Text("Select others") }
        }
        group.items.forEach { item ->
            CleanupItemRow(
                item = item,
                isFavourite = item.toFavouriteKey() in favouriteKeys,
                isSelected = isSelected(item),
                keeperBadge = item == group.keeper,
                onClick = { onToggleItem(item) },
            )
        }
    }
}

@Composable
private fun SimilarGroupSection(
    group: SimilarGroup,
    favouriteKeys: Set<FavouriteKey>,
    isSelected: (MediaItem) -> Boolean,
    onToggleItem: (MediaItem) -> Unit,
    onSelectGroup: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = cleanupCountLabel(group.items.size, "photo", "photos") ?: "Empty group",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onSelectGroup) { Text("Select group") }
        }
        group.items.forEach { item ->
            CleanupItemRow(
                item = item,
                isFavourite = item.toFavouriteKey() in favouriteKeys,
                isSelected = isSelected(item),
                onClick = { onToggleItem(item) },
            )
        }
    }
}

@Composable
private fun CleanupItemRow(
    item: MediaItem,
    isFavourite: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    keeperBadge: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics { selected = isSelected }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(item.uri)
                    .size(128)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                ),
            )
            if (isFavourite) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = "Favourite",
                    tint = Color(0xFFE53935),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(2.dp)
                        .size(14.dp),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = item.name.ifBlank { "Item ${item.id}" },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    MediaDetailsFormatter.formatSize(item.sizeBytes),
                    item.dateAdded.takeIf { it > 0L }?.let { formatDate(it) },
                    item.bucketDisplayName.ifBlank { null },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (keeperBadge) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = "Keep",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun CleanupTrashBar(
    selectedCount: Int,
    canTrash: Boolean,
    onTrash: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(tonalElevation = 3.dp, shadowElevation = 8.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel) { Text("Cancel") }
                Button(enabled = canTrash, onClick = onTrash) {
                    Text(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Move to Trash" else "Delete")
                }
            }
        }
    }
}
