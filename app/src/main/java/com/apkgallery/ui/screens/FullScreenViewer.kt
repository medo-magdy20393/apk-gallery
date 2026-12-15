package com.apkgallery.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import com.apkgallery.data.AndroidMediaDetailsReader
import com.apkgallery.data.FavouritesSource
import com.apkgallery.data.MediaSource
import com.apkgallery.domain.MediaDetails
import com.apkgallery.domain.nextSlideshowPhotoIndex
import com.apkgallery.domain.toFavouriteKey
import com.apkgallery.domain.MediaItem as DomainMediaItem
import com.apkgallery.ui.components.MediaActions
import com.apkgallery.ui.components.MoveToAlbumDialog
import com.apkgallery.ui.components.galleryMediaActions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ties loaded details to the item they belong to, so a page change can never show stale facts. */
private data class LoadedInfo(val itemKey: String, val details: MediaDetails)

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
fun FullScreenViewer(
    items: List<DomainMediaItem>,
    initialPage: Int,
    onBack: (lastViewedPage: Int) -> Unit,
    favouritesSource: FavouritesSource,
    mediaSource: MediaSource,
    modifier: Modifier = Modifier,
) {
    val allItems by mediaSource.observeMediaItems().collectAsState(initial = emptyList())
    FullScreenViewer(
        items, initialPage, onBack, favouritesSource, allItems,
        galleryMediaActions(favouritesSource), modifier = modifier,
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
internal fun FullScreenViewer(
    items: List<DomainMediaItem>,
    initialPage: Int,
    onBack: (lastViewedPage: Int) -> Unit,
    favouritesSource: FavouritesSource,
    allItems: List<DomainMediaItem>,
    mediaActions: MediaActions,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedItemKey: String? = null,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { items.size },
    )
    val goBack = { onBack(pagerState.currentPage) }
    var chromeVisible by remember { mutableStateOf(true) }
    var slideshowActive by remember { mutableStateOf(false) }
    val favourites by favouritesSource.observeFavourites().collectAsState(initial = emptyList())
    val favouriteKeys = remember(favourites) { favourites.map { it.key }.toSet() }
    val scope = rememberCoroutineScope()
    val swipeThresholdPx = with(LocalDensity.current) { 180.dp.toPx() }
    val swipeOffset = remember { Animatable(0f) }
    var swipeDragOffset by remember { mutableFloatStateOf(0f) }
    val view = LocalView.current

    DisposableEffect(view, slideshowActive) {
        val wasKeepingScreenOn = view.keepScreenOn
        if (slideshowActive) view.keepScreenOn = true
        onDispose { view.keepScreenOn = wasKeepingScreenOn }
    }

    var showMoveDialog by remember { mutableStateOf(false) }
    var copyDialogItem by remember { mutableStateOf<DomainMediaItem?>(null) }

    // Details are read only while the sheet is open, never up front. The
    // container-provided reader is overridable in tests; the fallback keeps
    // direct callers of this composable working.
    val context = LocalContext.current
    val defaultInfoReader = remember(context) { AndroidMediaDetailsReader(context) }
    val infoReader = LocalMediaDetailsReader.current ?: defaultInfoReader
    var showInfo by remember { mutableStateOf(false) }
    var loadedInfo by remember { mutableStateOf<LoadedInfo?>(null) }

    if (items.isEmpty()) {
        BackHandler(onBack = goBack)
        LaunchedEffect(Unit) { goBack() }
        return
    }
    LaunchedEffect(items.size) {
        if (pagerState.currentPage >= items.size) {
            if (items.isEmpty()) {
                goBack()
            } else {
                pagerState.scrollToPage(items.size - 1)
            }
        }
    }
    val currentItem = items.getOrNull(pagerState.currentPage)
    if (currentItem == null) {
        BackHandler(onBack = goBack)
        return
    }
    val currentKey = remember(currentItem) {
        currentItem.toFavouriteKey()
    }
    val isFavourite = currentKey in favouriteKeys

    BackHandler {
        if (slideshowActive) slideshowActive = false else goBack()
    }

    LaunchedEffect(slideshowActive, pagerState.settledPage) {
        if (!slideshowActive) return@LaunchedEffect
        val settledPage = pagerState.settledPage
        val current = items.getOrNull(settledPage) ?: run {
            slideshowActive = false
            return@LaunchedEffect
        }
        if (!current.isVideo) delay(5_000)
        val next = nextSlideshowPhotoIndex(items, settledPage)
        if (next == null) slideshowActive = false
        else pagerState.animateScrollToPage(next)
    }

    LaunchedEffect(slideshowActive) {
        chromeVisible = !slideshowActive
    }

    val infoItemKey = remember(currentItem) {
        "${currentItem.id}:${currentItem.isVideo}:${currentItem.uri}"
    }
    LaunchedEffect(showInfo, infoItemKey) {
        // Clear first: while reloading, the sheet must show Loading rather
        // than the previous page's facts. Dismissing clears it for next open.
        loadedInfo = null
        if (!showInfo) return@LaunchedEffect
        val fresh = try {
            infoReader.read(currentItem)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            MediaDetails()
        }
        loadedInfo = LoadedInfo(infoItemKey, fresh)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val offset = swipeOffset.value + swipeDragOffset
                val progress = (offset / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                alpha = 1f - progress * 0.65f
            }
            .background(Color.Black)
            .pointerInput(slideshowActive) {
                if (slideshowActive) {
                    awaitEachGesture {
                        awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                        if (up != null) {
                            up.consume()
                            slideshowActive = false
                        }
                    }
                }
            },
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val item = items.getOrNull(page) ?: return@HorizontalPager
            if (item.isVideo) {
                VideoPage(
                    item = item,
                    isCurrentPage = page == pagerState.currentPage && !slideshowActive,
                )
            } else {
                PhotoPage(
                    item = item,
                    isCurrentPage = page == pagerState.currentPage,
                    onSwipeDrag = { delta ->
                        swipeDragOffset = (swipeDragOffset + delta).coerceAtLeast(0f)
                    },
                    onSwipeEnd = { completed ->
                        val offset = swipeOffset.value + swipeDragOffset
                        if (completed && offset > swipeThresholdPx) {
                            swipeDragOffset = 0f
                            goBack()
                        } else scope.launch {
                            swipeOffset.snapTo(offset)
                            swipeDragOffset = 0f
                            swipeOffset.animateTo(0f, spring())
                        }
                    },
                    modifier = Modifier.graphicsLayer { translationY = swipeOffset.value + swipeDragOffset }.let { pageModifier ->
                        if ("${item.id}:${item.isVideo}" == sharedItemKey && sharedTransitionScope != null && animatedVisibilityScope != null) {
                            with(sharedTransitionScope) {
                                pageModifier.sharedElement(
                                    rememberSharedContentState(sharedItemKey ?: ""),
                                    animatedVisibilityScope = animatedVisibilityScope,
                                )
                            }
                        } else pageModifier
                    },
                    onTap = {
                        if (slideshowActive) slideshowActive = false
                        else chromeVisible = !chromeVisible
                    },
                )
            }
        }

        ViewerChrome(
            visible = chromeVisible,
            currentPage = pagerState.currentPage,
            pageCount = items.size,
            isFavourite = isFavourite,
            onBack = goBack,
            onEdit = { mediaActions.edit(currentItem) },
            onMove = { showMoveDialog = true },
            onCopy = { copyDialogItem = currentItem },
            onSetAs = { mediaActions.setAs(currentItem) },
            canCopy = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
            canSetAs = !currentItem.isVideo,
            onInfo = { showInfo = true },
            onShare = { mediaActions.share(currentItem) },
            onDelete = { mediaActions.delete(listOf(currentItem), goBack) },
            onToggleFavourite = { scope.launch { favouritesSource.toggle(currentKey) } },
            onSlideshow = {
                slideshowActive = true
                chromeVisible = false
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        if (showInfo) {
            InfoSheet(
                details = loadedInfo?.takeIf { it.itemKey == infoItemKey }?.details,
                onDismiss = { showInfo = false },
            )
            // Back closes the sheet first; the viewer's own BackHandler is
            // registered earlier, so this later one wins while the sheet is up.
            BackHandler {
                showInfo = false
                loadedInfo = null
            }
        }

        if (showMoveDialog) {
            MoveToAlbumDialog(
                items = listOf(currentItem),
                allItems = allItems,
                onPick = { album ->
                    showMoveDialog = false
                    mediaActions.move(listOf(currentItem), album, goBack)
                },
                onDismiss = { showMoveDialog = false },
            )
        }

        copyDialogItem?.let { sourceItem ->
            MoveToAlbumDialog(
                items = listOf(sourceItem),
                allItems = allItems,
                title = "Copy to album",
                onPick = { album ->
                    copyDialogItem = null
                    mediaActions.copy(sourceItem, album) { /* The source remains in the viewer. */ }
                },
                onDismiss = { copyDialogItem = null },
            )
        }
    }
}
