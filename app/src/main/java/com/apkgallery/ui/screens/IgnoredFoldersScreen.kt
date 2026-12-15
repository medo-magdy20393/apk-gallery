package com.apkgallery.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.data.MediaSource
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IgnoredFoldersScreen(
    mediaSource: MediaSource,
    ignoredFoldersSource: IgnoredFoldersSource,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allItems by mediaSource.observeMediaItems().collectAsState(initial = emptyList())
    val ignoredBucketIds by ignoredFoldersSource.observeIgnoredBucketIds().collectAsState(initial = emptySet())
    val scope = rememberCoroutineScope()

    val bucketNames = remember(allItems) {
        allItems.groupBy { it.bucketId }.mapValues { (_, items) ->
            items.first().bucketDisplayName
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ignored folders") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        modifier = modifier,
    ) { paddingValues ->
        if (ignoredBucketIds.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "No ignored folders",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
            ) {
                items(ignoredBucketIds.toList().sorted(), key = { it }) { bucketId ->
                    IgnoredFolderRow(
                        bucketId = bucketId,
                        displayName = bucketNames[bucketId] ?: bucketId,
                        onRestore = { scope.launch { ignoredFoldersSource.unignore(bucketId) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun IgnoredFolderRow(
    bucketId: String,
    displayName: String,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = displayName,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRestore) {
            Text("Restore")
        }
    }
}
