package com.apkgallery.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * The viewer's chrome: counter, Back, the heart, Share, Delete and a More
 * menu for the less-used actions (Edit, Move, Copy, Set as, Slideshow, Info).
 * The heart keeps its red tint and its place in the bar regardless of the
 * dynamic palette, exactly as before.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ViewerChrome(
    visible: Boolean,
    currentPage: Int,
    pageCount: Int,
    isFavourite: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onSetAs: () -> Unit,
    canCopy: Boolean,
    canSetAs: Boolean,
    onInfo: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onToggleFavourite: () -> Unit,
    onSlideshow: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var moreMenuExpanded by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically() + fadeIn(),
        exit = slideOutVertically() + fadeOut(),
        modifier = modifier,
    ) {
        TopAppBar(
            title = {
                Text(
                    text = "${currentPage + 1} / $pageCount",
                    color = Color.White,
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
            },
            actions = {
                IconButton(onClick = onToggleFavourite) {
                    Icon(
                        imageVector = if (isFavourite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isFavourite) "Remove from Favourites" else "Add to Favourites",
                        tint = Color(0xFFE53935),
                    )
                }

                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share",
                        tint = Color.White,
                    )
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Move to Trash" else "Delete",
                        tint = Color.White,
                    )
                }

                Box {
                    IconButton(onClick = { moreMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "More",
                            tint = Color.White,
                        )
                    }

                    DropdownMenu(
                        expanded = moreMenuExpanded,
                        onDismissRequest = { moreMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            onClick = {
                                moreMenuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Move to album") },
                            onClick = {
                                moreMenuExpanded = false
                                onMove()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Copy to album") },
                            onClick = { moreMenuExpanded = false; onCopy() },
                            enabled = canCopy,
                        )
                        DropdownMenuItem(
                            text = { Text("Set as") },
                            onClick = { moreMenuExpanded = false; onSetAs() },
                            enabled = canSetAs,
                        )
                        DropdownMenuItem(
                            text = { Text("Slideshow") },
                            onClick = { moreMenuExpanded = false; onSlideshow() },
                        )
                        DropdownMenuItem(
                            text = { Text("Info") },
                            onClick = {
                                moreMenuExpanded = false
                                onInfo()
                            },
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Black.copy(alpha = 0.6f),
                navigationIconContentColor = Color.White,
                titleContentColor = Color.White,
            ),
        )
    }
}
