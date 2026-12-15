package com.apkgallery.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as Media3MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.apkgallery.domain.MediaItem as DomainMediaItem

@Composable
internal fun VideoPage(
    item: DomainMediaItem,
    isCurrentPage: Boolean,
) {
    val context = LocalContext.current

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    val mediaItem = remember(item.uri) {
        Media3MediaItem.fromUri(item.uri)
    }

    // Only the on-screen page holds buffered media: prefetched neighbours
    // keep a player instance but with no media queued, so swiping through
    // an album of videos doesn't buffer them all.
    LaunchedEffect(isCurrentPage, mediaItem) {
        if (isCurrentPage) {
            player.setMediaItem(mediaItem)
            player.prepare()
            player.playWhenReady = true
        } else {
            player.playWhenReady = false
            player.stop()
            player.clearMediaItems()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
