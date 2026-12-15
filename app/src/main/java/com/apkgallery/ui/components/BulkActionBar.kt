package com.apkgallery.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
internal fun BulkActionBar(
    hasFavouritable: Boolean,
    hasUnfavouritable: Boolean,
    canAct: Boolean,
    onFavourite: () -> Unit,
    onUnfavourite: () -> Unit,
    onShare: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onFavourite,
                enabled = hasFavouritable,
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = "Favourite selected",
                    tint = Color(0xFFE53935),
                )
            }

            IconButton(
                onClick = onUnfavourite,
                enabled = hasUnfavouritable,
            ) {
                Icon(
                    imageVector = Icons.Outlined.FavoriteBorder,
                    contentDescription = "Unfavourite selected",
                )
            }

            IconButton(onClick = onShare, enabled = canAct) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Share selected",
                )
            }

            IconButton(onClick = onMove, enabled = canAct) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.DriveFileMove,
                    contentDescription = "Move selected",
                )
            }

            IconButton(onClick = onDelete, enabled = canAct) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Move selected to Trash" else "Delete selected",
                )
            }
        }
    }
}
