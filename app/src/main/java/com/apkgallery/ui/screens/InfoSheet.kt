package com.apkgallery.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.apkgallery.data.MediaDetailsReader
import com.apkgallery.domain.MediaDetails
import com.apkgallery.domain.MediaDetailsFormatter

/** Provided once by MainActivity from the app container; fakes in tests. */
val LocalMediaDetailsReader = staticCompositionLocalOf<MediaDetailsReader?> { null }

/**
 * Read-only Material 3 bottom sheet for the current item's Media Details.
 * The caller supplies the already-loaded details (or null while loading), so
 * a page change can never leave an old item's facts on screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InfoSheet(
    details: MediaDetails?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        InfoSheetContent(details = details)
    }
}

/** The sheet's body, split out so it can be tested without a modal window. */
@Composable
internal fun InfoSheetContent(
    details: MediaDetails?,
    modifier: Modifier = Modifier,
) {
    Column(
        // ModalBottomSheet coordinates nested scroll with its content, so a
        // scrollable body keeps drag-to-dismiss while every row stays reachable
        // on short viewports, in landscape and at large font sizes.
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
    ) {
        Text(
            text = "Info",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(8.dp))
        if (details == null) {
            Text("Loading details…", style = MaterialTheme.typography.bodyMedium)
        } else {
            val rows = remember(details) { MediaDetailsFormatter.rows(details) }
            if (rows.isEmpty()) {
                Text("Details unavailable", style = MaterialTheme.typography.bodyMedium)
            }
            rows.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = row.label,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = row.value,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1.5f),
                    )
                }
            }
        }
    }
}
