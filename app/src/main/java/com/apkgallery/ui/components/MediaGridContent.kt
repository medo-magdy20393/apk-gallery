package com.apkgallery.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.apkgallery.data.FavouritesSource
import com.apkgallery.data.MediaSource
import com.apkgallery.data.SettingsSource
import com.apkgallery.data.DEFAULT_GRID_COLUMNS
import com.apkgallery.data.MIN_GRID_COLUMNS
import com.apkgallery.data.MAX_GRID_COLUMNS
import com.apkgallery.domain.DateGroup
import com.apkgallery.domain.DateGroupUseCase
import com.apkgallery.domain.FavouriteKey
import com.apkgallery.domain.MediaItem
import com.apkgallery.domain.toFavouriteKey
import com.apkgallery.ui.screens.FullScreenViewer
import kotlinx.coroutines.launch
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay

@Composable
private fun DateScrubberOverlay(
    fraction: Float,
    label: String?,
    alpha: Float,
    onProgress: (Float) -> Unit,
) {
    var trackSize by remember { mutableStateOf(IntSize.Zero) }
    var bubbleHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val targetY = (fraction.coerceIn(0f, 1f) * trackSize.height).toInt()
    val thumbY = (targetY - with(density) { 6.dp.roundToPx() })
        .coerceIn(0, (trackSize.height - with(density) { 12.dp.roundToPx() }).coerceAtLeast(0))
    val bubbleY = (targetY - bubbleHeight / 2).coerceIn(0, (trackSize.height - bubbleHeight).coerceAtLeast(0))

    Box(Modifier.fillMaxSize().onSizeChanged { trackSize = it }) {
        Box(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(40.dp)
                .graphicsLayer { this.alpha = alpha }
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    setProgress { target -> onProgress(target.coerceIn(0f, 1f)); true }
                },
        ) {
            Box(Modifier.align(Alignment.Center).width(3.dp).fillMaxHeight()
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f), RoundedCornerShape(4.dp)))
            Box(Modifier.align(Alignment.TopCenter).offset(y = with(density) { thumbY.toDp() })
                .width(12.dp).height(12.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp)))
        }
        if (label != null) {
            Box(
                Modifier.align(Alignment.TopEnd)
                    .offset(x = (-48).dp, y = with(density) { bubbleY.toDp() })
                    .graphicsLayer { this.alpha = alpha }
                    .onSizeChanged { bubbleHeight = it.height },
            ) {
                Surface(
                    modifier = Modifier.clearAndSetSemantics { },
                    shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.inverseSurface,
                ) {
                    Text(label, modifier = Modifier.requiredWidthIn(min = 120.dp).padding(horizontal = 10.dp, vertical = 6.dp),
                        color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun MediaGridContent(
    title: String,
    items: List<MediaItem>,
    favouritesSource: FavouritesSource,
    mediaSource: MediaSource,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    settingsSource: SettingsSource? = null,
    /** Hides this grid's own browsing top bar while keeping multi-select. */
    embedded: Boolean = false,
    /** Extra actions shown in the browsing top bar, before the Columns menu. */
    actions: @Composable RowScope.() -> Unit = {},
    /**
     * Content above the grid while browsing, such as a search field. It is only
     * composed while browsing, so it can never change the shown items while the
     * viewer is open or multi-select is active.
     */
    header: @Composable () -> Unit = {},
    /** Replaces the default "No items" text when there is nothing to show. */
    emptyContent: (@Composable () -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val gridColumns by (settingsSource?.gridColumns ?: remember { kotlinx.coroutines.flow.MutableStateFlow(DEFAULT_GRID_COLUMNS) })
        .collectAsState(initial = DEFAULT_GRID_COLUMNS)
    var interactiveColumns by remember { mutableIntStateOf(gridColumns) }
    var pendingColumns by remember { mutableIntStateOf(-1) }
    LaunchedEffect(gridColumns) {
        if (pendingColumns == gridColumns) pendingColumns = -1
        else if (pendingColumns == -1) interactiveColumns = gridColumns
    }
    val columnWriterLatest by rememberUpdatedState<(Int) -> Unit>({ count ->
        settingsSource?.let { source -> scope.launch { source.setGridColumns(count) } }
    })
    val pinchRule = remember { GridColumnPinch() }
    var gridWidthPx by remember { mutableIntStateOf(0) }
    val requestSizePx = remember(gridWidthPx, interactiveColumns) {
        if (gridWidthPx == 0) 512 else ((gridWidthPx / interactiveColumns.toFloat()).toInt()).coerceIn(128, 2048)
    }
    val allItems by mediaSource.observeMediaItems().collectAsState(initial = emptyList())
    val referenceNow = remember { System.currentTimeMillis() }
    val dateGroups = remember(items, referenceNow) { DateGroupUseCase.groupByDate(items, referenceNow) }
    val gridOrderItems = remember(dateGroups) { DateGroupUseCase.flattenInGridOrder(dateGroups) }
    val favourites by favouritesSource.observeFavourites().collectAsState(initial = emptyList())
    val favouriteKeys = remember(favourites) { favourites.map { it.key }.toSet() }
    val indexByKey = remember(gridOrderItems) {
        buildMap {
            gridOrderItems.forEachIndexed { i, it ->
                put("${it.id}:${it.isVideo}", i)
            }
        }
    }

    var viewerOpen by remember { mutableStateOf(false) }
    var viewerStartIndex by remember { mutableIntStateOf(0) }

    // Hoisted above the viewer branch so the scroll position survives while
    // the viewer overlay is open; on viewer back we scroll to the last item.
    val gridState = rememberLazyGridState()

    // Bounds are published by the tiles and remembered once, so an in-flight
    // stroke never loses its hit-test data on recomposition.
    val dragSelection = remember { DragSelectionState() }

    var multiSelectState by remember { mutableStateOf(MultiSelectState()) }
    var showMoveDialog by remember { mutableStateOf(false) }
    val mediaActions = galleryMediaActions(favouritesSource)
    val clearSelection = { multiSelectState = multiSelectState.clear() }

    val selectedItems = remember(items, multiSelectState.selectedKeys) {
        items.filter { it.toFavouriteKey() in multiSelectState.selectedKeys }
    }

    val hasFavouritable = remember(selectedItems, favouriteKeys) {
        selectedItems.any { it.toFavouriteKey() !in favouriteKeys }
    }

    val hasUnfavouritable = remember(selectedItems, favouriteKeys) {
        selectedItems.any { it.toFavouriteKey() in favouriteKeys }
    }

    // Drag-selection helpers. Defined after multiSelectState/gridOrderItems so
    // they can read them; tiles always call the latest copy via
    // rememberUpdatedState, so in-flight strokes never see stale state.
    val multiSelectStateLatest by rememberUpdatedState(multiSelectState)

    fun addKeyToSelection(key: FavouriteKey) {
        val current = multiSelectStateLatest
        if (key !in current.selectedKeys) {
            multiSelectState = if (current.isSelecting) {
                current.copy(selectedKeys = current.selectedKeys + key)
            } else {
                current.startSelect(key)
            }
        }
    }

    fun toggleKeyInSelection(key: FavouriteKey) {
        val current = multiSelectStateLatest
        multiSelectState = if (current.isSelecting) current.toggle(key) else current.startSelect(key)
    }

    fun handleDragPosition(draggingTileKey: String, positionInTile: Offset) {
        val visibleKeys = gridState.layoutInfo.visibleItemsInfo
            .mapNotNull { it.key as? String }
            .toSet()
        val hitKey = dragSelection.dragHitKey(draggingTileKey, positionInTile, visibleKeys) ?: return
        val index = indexByKey[hitKey] ?: return
        val hit = gridOrderItems.getOrNull(index) ?: return
        addKeyToSelection(hit.toFavouriteKey())
    }

    BackHandler(enabled = multiSelectState.isSelecting) {
        multiSelectState = multiSelectState.clear()
    }

    var sharedReturnKey by remember { mutableStateOf<String?>(null) }
    val sharedEntryKey = remember(gridOrderItems, viewerStartIndex) {
        gridOrderItems.getOrNull(viewerStartIndex)?.let { "${it.id}:${it.isVideo}" }
    }

    SharedTransitionLayout(modifier = modifier.fillMaxSize()) {
        val shared = this@SharedTransitionLayout
        val viewerTransition = updateTransition(viewerOpen, label = "gallery-viewer-transition")
        viewerTransition.AnimatedContent(
            transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) },
        ) { targetOpen ->
            val visibility = this@AnimatedContent
            LaunchedEffect(targetOpen, sharedReturnKey, visibility.transition) {
                if (!targetOpen && sharedReturnKey != null) {
                    snapshotFlow {
                        !viewerTransition.isRunning &&
                            viewerTransition.currentState == false &&
                            viewerTransition.targetState == false &&
                            !shared.isTransitionActive
                    }.first { it }
                    sharedReturnKey = null
                }
            }
            if (targetOpen) {
                FullScreenViewer(
                    items = gridOrderItems,
                    initialPage = viewerStartIndex,
                    onBack = { lastPage ->
                        val lastItem = gridOrderItems.getOrNull(lastPage)
                        sharedReturnKey = lastItem?.let { "${it.id}:${it.isVideo}" }
                        val cellIndex = DateGroupUseCase.gridCellIndexForPagerIndex(dateGroups, lastPage)
                        gridState.requestScrollToItem(cellIndex)
                        viewerOpen = false
                    },
                    favouritesSource = favouritesSource,
                    allItems = allItems,
                    mediaActions = mediaActions,
                    sharedTransitionScope = shared,
                    animatedVisibilityScope = visibility,
                    sharedItemKey = sharedReturnKey ?: sharedEntryKey,
                )
            } else {
                val activeKey = if (viewerOpen || sharedReturnKey != null) {
                    sharedReturnKey ?: sharedEntryKey
                } else null
                MediaGridBody(
                    title = title,
                    gridColumns = interactiveColumns,
                    requestSizePx = requestSizePx,
                    onColumnsChange = {
                        pinchRule.reset()
                        interactiveColumns = it
                        if (settingsSource == null || it == gridColumns) pendingColumns = -1
                        else pendingColumns = it
                        columnWriterLatest(it)
                    },
                    onPinchZoom = { zoom ->
                        val next = pinchRule.onZoom(zoom, interactiveColumns)
                        if (next != interactiveColumns) {
                            interactiveColumns = next
                            if (settingsSource == null || next == gridColumns) pendingColumns = -1
                            else pendingColumns = next
                            columnWriterLatest(next)
                        }
                    },
                    onGestureEnd = { pinchRule.reset() },
                    onGridMeasured = { gridWidthPx = it },
                    favouritesSource = favouritesSource,
                    onBack = onBack,
                    embedded = embedded,
                    actions = actions,
                    header = header,
                    emptyContent = emptyContent,
                    paddingModifier = Modifier,
                    gridState = gridState,
                    dragSelection = dragSelection,
                    multiSelectState = multiSelectState,
                    setMultiSelectState = { multiSelectState = it },
                    multiSelectStateLatest = { multiSelectStateLatest },
                    setShowMoveDialog = { showMoveDialog = it },
                    mediaActions = mediaActions,
                    selectedItems = selectedItems,
                    favouriteKeys = favouriteKeys,
                    hasFavouritable = hasFavouritable,
                    hasUnfavouritable = hasUnfavouritable,
                    scope = scope,
                    gridOrderItems = gridOrderItems,
                    dateGroups = dateGroups,
                    scrubberGroups = dateGroups,
                    indexByKey = indexByKey,
                    handleDragPosition = ::handleDragPosition,
                    toggleKeyInSelection = ::toggleKeyInSelection,
                    clearSelection = clearSelection,
                    onOpenViewer = { viewerStartIndex = it; sharedReturnKey = null; viewerOpen = true },
                    sharedKey = activeKey,
                    sharedTransitionScope = shared,
                    animatedVisibilityScope = visibility,
                )
            }
        }
    }

    if (showMoveDialog) {
        MoveToAlbumDialog(
            items = selectedItems,
            allItems = allItems,
            onPick = { album ->
                showMoveDialog = false
                mediaActions.move(selectedItems, album, clearSelection)
            },
            onDismiss = { showMoveDialog = false },
        )
    }
}

// The grid remains composed as AnimatedContent's outgoing branch, so it can
// participate in the matched transition while retaining its hoisted state.
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun MediaGridBody(
    title: String, gridColumns: Int, requestSizePx: Int, onColumnsChange: (Int) -> Unit,
    onPinchZoom: (Float) -> Unit, onGestureEnd: () -> Unit, onGridMeasured: (Int) -> Unit, favouritesSource: FavouritesSource,
    onBack: () -> Unit, embedded: Boolean, actions: @Composable RowScope.() -> Unit,
    header: @Composable () -> Unit, emptyContent: (@Composable () -> Unit)?,
    paddingModifier: Modifier, gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    dragSelection: DragSelectionState, multiSelectState: MultiSelectState,
    setMultiSelectState: (MultiSelectState) -> Unit, multiSelectStateLatest: () -> MultiSelectState,
    setShowMoveDialog: (Boolean) -> Unit,
    mediaActions: MediaActions, selectedItems: List<MediaItem>, favouriteKeys: Set<FavouriteKey>,
    hasFavouritable: Boolean, hasUnfavouritable: Boolean, scope: kotlinx.coroutines.CoroutineScope,
    gridOrderItems: List<MediaItem>, dateGroups: List<DateGroup>, indexByKey: Map<String, Int>,
    scrubberGroups: List<DateGroup>,
    handleDragPosition: (String, Offset) -> Unit,
    toggleKeyInSelection: (FavouriteKey) -> Unit, clearSelection: () -> Unit,
    onOpenViewer: (Int) -> Unit,
    sharedKey: String?, sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
) {
    var showColumnsMenu by remember { mutableStateOf(false) }
    var scrubberActive by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val layoutDirection = LocalLayoutDirection.current
    val showScrubber = scrubberGroups.size >= 8 && (gridState.isScrollInProgress || dragging || scrubberActive)
    val scrubberAlpha by animateFloatAsState(if (showScrubber) 1f else 0f, label = "date-scrubber-alpha")
    val visibleCellIndex by remember(gridState, scrubberGroups.size) {
        derivedStateOf { if (scrubberGroups.size >= 8) gridState.firstVisibleItemIndex else 0 }
    }
    val scrollFraction by remember(scrubberGroups, visibleCellIndex) {
        derivedStateOf { if (scrubberGroups.size >= 8) DateGroupUseCase.fractionForGridCellIndex(scrubberGroups, visibleCellIndex) else 0f }
    }
    val fraction = dragFraction ?: scrollFraction
    val label = remember(scrubberGroups, fraction) {
        if (scrubberGroups.size >= 8) DateGroupUseCase.labelAtFraction(scrubberGroups, fraction) else null
    }
    var activityRevision by remember { mutableIntStateOf(0) }
    LaunchedEffect(gridState.isScrollInProgress, dragging, activityRevision) {
        if (gridState.isScrollInProgress || dragging) scrubberActive = true
        else if (scrubberActive) {
            delay(1_000)
            if (!gridState.isScrollInProgress && !dragging) {
                scrubberActive = false
                dragFraction = null
            }
        }
    }
    val showScrubberLatest by rememberUpdatedState(showScrubber)
    val onPinchZoomLatest by rememberUpdatedState(onPinchZoom)
    val onGestureEndLatest by rememberUpdatedState(onGestureEnd)
    Scaffold(
        topBar = {
            if (multiSelectState.isSelecting) {
                TopAppBar(
                    title = { Text("${multiSelectState.selectionCount} selected") },
                    navigationIcon = {
                        IconButton(onClick = {
                            setMultiSelectState(multiSelectState.clear())
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Cancel selection",
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            setMultiSelectState(multiSelectState.selectAll(
                                gridOrderItems.map { it.toFavouriteKey() }.toSet()
                            ))
                        }) {
                            Icon(
                                imageVector = Icons.Filled.SelectAll,
                                contentDescription = "Select all",
                            )
                        }
                        IconButton(onClick = {
                            setMultiSelectState(multiSelectState.clearSelection())
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Deselect,
                                contentDescription = "Unselect all",
                            )
                        }
                    },
                )
            } else if (!embedded) {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                            )
                        }
                    },
                    actions = {
                        actions()
                        Box {
                            TextButton(onClick = { showColumnsMenu = true }) {
                                Text("Columns · $gridColumns", style = MaterialTheme.typography.labelLarge)
                            }
                            DropdownMenu(expanded = showColumnsMenu, onDismissRequest = { showColumnsMenu = false }) {
                                (MIN_GRID_COLUMNS..MAX_GRID_COLUMNS).forEach { count ->
                                    DropdownMenuItem(
                                        text = { Text("$count columns") },
                                        onClick = { showColumnsMenu = false; onColumnsChange(count) },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (multiSelectState.isSelecting) {
                BulkActionBar(
                    hasFavouritable = hasFavouritable,
                    hasUnfavouritable = hasUnfavouritable,
                    canAct = selectedItems.isNotEmpty(),
                    onFavourite = {
                        val keysToFavourite = selectedItems
                            .map { it.toFavouriteKey() }
                            .filter { it !in favouriteKeys }
                        scope.launch {
                            keysToFavourite.forEach { favouritesSource.toggle(it) }
                            setMultiSelectState(multiSelectState.clear())
                        }
                    },
                    onUnfavourite = {
                        val keysToUnfavourite = selectedItems
                            .map { it.toFavouriteKey() }
                            .filter { it in favouriteKeys }
                        scope.launch {
                            keysToUnfavourite.forEach { favouritesSource.toggle(it) }
                            setMultiSelectState(multiSelectState.clear())
                        }
                    },
                    onShare = { mediaActions.share(selectedItems, clearSelection) },
                    onMove = {
                        if (selectedItems.isNotEmpty()) setShowMoveDialog(true)
                    },
                    onDelete = {
                        mediaActions.delete(selectedItems, clearSelection)
                    },
                )
            }
        },
        modifier = paddingModifier,
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            // Browsing chrome (for example a search field) is composed only
            // while browsing, so it cannot change the query or navigate away
            // while the viewer is open or multi-select is active.
            if (!multiSelectState.isSelecting) {
                header()
                if (embedded && title.isNotBlank()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            if (dateGroups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    if (emptyContent != null) {
                        emptyContent()
                    } else {
                        Text(
                            text = "No items",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            } else {
                Box(Modifier.fillMaxWidth().weight(1f).pointerInput(scrubberGroups, layoutDirection) {
                    if (scrubberGroups.size < 8) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val trailing = if (layoutDirection == LayoutDirection.Ltr) down.position.x >= size.width - 40.dp.toPx() else down.position.x <= 40.dp.toPx()
                        if (!trailing || !showScrubberLatest) return@awaitEachGesture
                        var previous = down.position
                        var totalX = 0f
                        var totalY = 0f
                        var captured = false
                        var lastCell = -1
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val active = event.changes.filter { it.pressed }
                                if (active.size > 1) break
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val delta = change.position - previous
                                previous = change.position
                                if (!captured) {
                                    totalX += delta.x
                                    totalY += delta.y
                                    if (kotlin.math.abs(totalX) > viewConfiguration.touchSlop && kotlin.math.abs(totalX) >= kotlin.math.abs(totalY)) break
                                    if (kotlin.math.abs(totalY) > viewConfiguration.touchSlop) {
                                        captured = true
                                        dragging = true
                                    } else continue
                                }
                                change.consume()
                                val next = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                dragFraction = next
                                scrubberActive = true
                                activityRevision++
                                val cell = DateGroupUseCase.gridCellIndexForFraction(scrubberGroups, next)
                                if (cell != lastCell) { gridState.requestScrollToItem(cell); lastCell = cell }
                            }
                        } finally { dragging = false }
                    }
                }) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridColumns),
                    state = gridState,
                    contentPadding = PaddingValues(1.dp),
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { onGridMeasured(it.width) }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var previousRadius = 0f
                                var wasMultiPointer = false
                                var previousPointerIds = emptySet<PointerId>()
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val active = event.changes.filter { it.pressed }
                                    if (active.size < 2) {
                                        if (wasMultiPointer) onGestureEndLatest()
                                        wasMultiPointer = false
                                        previousRadius = 0f
                                        previousPointerIds = emptySet()
                                        if (active.isEmpty()) break
                                    } else {
                                        val centerX = active.map { it.position.x }.average().toFloat()
                                        val centerY = active.map { it.position.y }.average().toFloat()
                                        val radius = active.map { change ->
                                            val dx = change.position.x - centerX
                                            val dy = change.position.y - centerY
                                            kotlin.math.sqrt(dx * dx + dy * dy)
                                        }.average().toFloat()
                                        val pointerIds = active.map { it.id }.toSet()
                                        if (wasMultiPointer && samePointerMembership(pointerIds, previousPointerIds) && previousRadius > 0f && radius > 0f) {
                                            onPinchZoomLatest(radius / previousRadius)
                                            event.changes.forEach { it.consume() }
                                        }
                                        wasMultiPointer = true
                                        previousRadius = radius
                                        previousPointerIds = pointerIds
                                    }
                                }
                            }
                        },
                ) {
                    dateGroups.forEach { group ->
                        item(key = "header:${group.label}", contentType = "header", span = { GridItemSpan(maxLineSpan) }) {
                            DateGroupHeader(group)
                        }
                        group.items.forEach { item ->
                            val tileKey = "${item.id}:${item.isVideo}"
                            val favouriteKey = item.toFavouriteKey()
                            item(key = tileKey, contentType = "tile") {
                                MediaTile(
                                    item = item,
                                    requestSizePx = requestSizePx,
                                    tileKey = tileKey,
                                    favouriteKey = favouriteKey,
                                    isFavourite = favouriteKey in favouriteKeys,
                                    isSelecting = multiSelectState.isSelecting,
                                    isSelected = favouriteKey in multiSelectState.selectedKeys,
                                    modifier = if (tileKey == sharedKey && !item.isVideo) {
                                        with(sharedTransitionScope) {
                                            Modifier.sharedElement(
                                                rememberSharedContentState(tileKey),
                                                animatedVisibilityScope = animatedVisibilityScope,
                                            )
                                        }
                                    } else Modifier,
                                    onClick = {
                                        if (multiSelectStateLatest().isSelecting) {
                                            toggleKeyInSelection(favouriteKey)
                                        } else {
                                            val index = indexByKey[tileKey]
                                            if (index != null) {
                                                onOpenViewer(index)
                                            }
                                        }
                                    },
                                    onDragStart = { key -> toggleKeyInSelection(key) },
                                    onDragPosition = { key, position -> handleDragPosition(key, position) },
                                    onTilePositioned = { key, bounds -> dragSelection.onTilePositioned(key, bounds) },
                                )
                            }
                        }
                    }
                }
                if (scrubberGroups.size >= 8) {
                    DateScrubberOverlay(
                        fraction = fraction, label = label, alpha = scrubberAlpha,
                        onProgress = { next ->
                            dragFraction = next
                            scrubberActive = true
                            activityRevision++
                            gridState.requestScrollToItem(DateGroupUseCase.gridCellIndexForFraction(scrubberGroups, next))
                        },
                    )
                }
                }
            }
        }
    }

}

internal fun samePointerMembership(current: Set<PointerId>, previous: Set<PointerId>): Boolean = current == previous

@Composable
private fun DateGroupHeader(
    group: DateGroup,
    modifier: Modifier = Modifier,
) {
    Text(
        text = group.label,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(horizontal = 8.dp, vertical = 6.dp),
    )
}
