package com.apkgallery.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.data.MediaAnalysisSource
import com.apkgallery.data.MediaSource
import com.apkgallery.domain.VisibilityUseCase
import com.apkgallery.domain.isCompleteFor
import com.apkgallery.domain.toFavouriteKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun CleanupAnalysisScreen(
    mediaSource: MediaSource,
    ignoredFoldersSource: IgnoredFoldersSource,
    analysisSource: MediaAnalysisSource,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onStartOver: suspend () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = remember(mediaSource, ignoredFoldersSource, analysisSource) {
        combine(
            mediaSource.observeMediaItems(),
            ignoredFoldersSource.observeIgnoredBucketIds(),
            analysisSource.observe(),
        ) { items, ignored, records ->
            val visible = VisibilityUseCase.visibleItems(items, ignored, emptySet(), false)
            val recordsByKey = records.associateBy { it.key }
            val sizeCounts = visible.asSequence().filter { it.sizeBytes > 0 }
                .groupingBy { it.sizeBytes }.eachCount()
            val counts = visible.count { item ->
                val record = recordsByKey[item.toFavouriteKey()]
                record.isCompleteFor(item, requiresContentHash = (sizeCounts[item.sizeBytes] ?: 0) > 1)
            }
            counts to visible.size
        }
    }
    val result by snapshot.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var startingOver by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { onStart() }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Cleanup") }, navigationIcon = { TextButton(onClick = onBack) { Text("Back") } }) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (val value = result) {
                null -> Text("Loading analysis…")
                else -> {
                    val analyzed = value.first
                    val total = value.second
                    if (total == 0) Text("No visible media to analyze.")
                    else {
                        Text("$analyzed of $total visible items analyzed")
                        LinearProgressIndicator(
                            progress = { analyzed.toFloat() / total },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            error?.let { Text(it) }
            Button(
                enabled = !startingOver,
                onClick = {
                    if (!startingOver) {
                        startingOver = true
                        error = null
                        scope.launch {
                            try { onStartOver() }
                            catch (cancelled: CancellationException) { throw cancelled }
                            catch (failure: Exception) { error = failure.message ?: "Could not start over." }
                            finally { startingOver = false }
                        }
                    }
                },
            ) { Text(if (startingOver) "Starting over…" else "Start over") }
        }
    }
}
