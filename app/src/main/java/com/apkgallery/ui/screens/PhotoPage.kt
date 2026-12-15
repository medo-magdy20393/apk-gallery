package com.apkgallery.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.imageLoader
import com.apkgallery.domain.MediaItem as DomainMediaItem
import com.apkgallery.ui.animatedImageLoader

@Composable
internal fun PhotoPage(
    item: DomainMediaItem,
    isCurrentPage: Boolean,
    onTap: () -> Unit,
    onSwipeDrag: (Float) -> Unit,
    onSwipeEnd: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isCurrentPage) {
        if (isCurrentPage) {
            scale = 1f
            offsetX = 0f
            offsetY = 0f
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onTap,
            ),
    ) {
        // Coil 2.7's AsyncImagePainter observes only `snapshotFlow { request }`:
        // swapping the loader for the same URI never re-executes the request, so
        // the old animated painter would keep animating on an inactive page.
        // Keying this subcomposition on the page mode forgets the old painter
        // (cancelling its request and stopping animation) and makes the new one
        // decode with the correct loader. Zoom/pan state is hoisted above the
        // key, so the viewport survives; the Box's clickable still owns taps.
        key(photoPainterKey(item.id, isCurrentPage)) {
            AsyncImage(
                model = item.uri,
                contentDescription = null,
                imageLoader = if (isCurrentPage) {
                    animatedImageLoader()
                } else {
                    // Coil's singleton is the still-only loader (GalleryApp.newImageLoader).
                    LocalContext.current.imageLoader
                },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pointerCount = event.changes.size
                                if (pointerCount >= 2) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                                    scale = newScale
                                    if (newScale > 1f) {
                                        offsetX += pan.x
                                        offsetY += pan.y
                                    } else {
                                        offsetX = 0f
                                        offsetY = 0f
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (scale > 1f) {
                                    val pan = event.calculatePan()
                                    offsetX += pan.x
                                    offsetY += pan.y
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .pointerInput(isCurrentPage, scale) {
                        if (isCurrentPage && scale <= 1f) awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val pointerId = down.id
                            var totalX = 0f
                            var totalY = 0f
                            var ownsGesture = false
                            var completed = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    // A second pointer belongs to the zoom recognizer; never
                                    // keep a partially claimed dismiss gesture across it.
                                    if (pressed.any { it.id != pointerId }) break
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) {
                                        if (ownsGesture) {
                                            onSwipeEnd(true)
                                            completed = true
                                        }
                                        break
                                    }
                                    val delta = change.positionChange()
                                    if (!ownsGesture) {
                                        totalX += delta.x
                                        totalY += delta.y
                                        val slop = viewConfiguration.touchSlop
                                        if (kotlin.math.abs(totalY) > slop || kotlin.math.abs(totalX) > slop) {
                                            if (shouldStartDismissGesture(totalX, totalY, slop)) {
                                                ownsGesture = true
                                                onSwipeDrag(totalY - slop)
                                                change.consume()
                                            } else break
                                        }
                                    } else {
                                        onSwipeDrag(delta.y)
                                        change.consume()
                                    }
                                }
                            } finally {
                                if (ownsGesture && !completed) onSwipeEnd(false)
                            }
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offsetX
                        translationY = offsetY
                    },
                contentScale = ContentScale.Fit,
            )
        }
    }
}

internal fun shouldStartDismissGesture(totalX: Float, totalY: Float, touchSlop: Float): Boolean =
    totalY > touchSlop && totalY > kotlin.math.abs(totalX) * 1.2f
