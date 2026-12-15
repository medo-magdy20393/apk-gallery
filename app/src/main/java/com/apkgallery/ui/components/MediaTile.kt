package com.apkgallery.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.apkgallery.domain.FavouriteKey
import com.apkgallery.domain.MediaItem

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MediaTile(
    item: MediaItem,
    tileKey: String,
    favouriteKey: FavouriteKey,
    isFavourite: Boolean,
    isSelecting: Boolean,
    isSelected: Boolean,
    requestSizePx: Int,
    onClick: () -> Unit,
    onDragStart: (FavouriteKey) -> Unit,
    onDragPosition: (String, Offset) -> Unit,
    onTilePositioned: (String, Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onClickLatest by rememberUpdatedState(onClick)
    val onDragStartLatest by rememberUpdatedState(onDragStart)
    val onDragPositionLatest by rememberUpdatedState(onDragPosition)
    val onTilePositionedLatest by rememberUpdatedState(onTilePositioned)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics {
                testTag = "media_tile"
                // Finger long-press is owned by the drag detector below, which
                // publishes nothing to accessibility: re-expose it here so
                // TalkBack keeps a "select" entry point on every tile.
                onLongClick("Select") {
                    onDragStartLatest(favouriteKey)
                    true
                }
            }
            .onGloballyPositioned { onTilePositionedLatest(tileKey, it.boundsInRoot()) }
            .combinedClickable(onClick = { onClickLatest() })
            .pointerInput(tileKey) {
                // Owns long-press: tap still goes to combinedClickable, while a
                // press held past the timeout enters selection and a continued
                // drag extends it (stroke selection). Deltas are consumed so the
                // stroke never fights the grid's scroll gesture.
                detectDragGesturesAfterLongPress(
                    onDragStart = { onDragStartLatest(favouriteKey) },
                    onDrag = { change, _ ->
                        onDragPositionLatest(tileKey, change.position)
                        change.consume()
                    },
                )
            },
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(item.uri)
                .size(requestSizePx.coerceIn(128, 2048))
                .build(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )

        if (isFavourite) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = "Favourite",
                tint = Color(0xFFE53935),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .size(16.dp),
            )
        }

        if (item.isVideo && item.durationMs > 0L) {
            Text(
                text = formatDuration(item.durationMs),
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(2.dp),
                    )
                    .padding(horizontal = 3.dp, vertical = 1.dp),
            )
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF1A73E8).copy(alpha = 0.25f)),
                contentAlignment = Alignment.TopEnd,
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier
                        .padding(4.dp)
                        .size(20.dp),
                )
            }
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
