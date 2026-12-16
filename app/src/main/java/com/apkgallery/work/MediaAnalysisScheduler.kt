package com.apkgallery.work

import android.content.Context
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.data.MediaAnalysisSource
import com.apkgallery.data.MediaSource
import com.apkgallery.domain.VisibilityUseCase
import com.apkgallery.domain.isCompleteFor
import com.apkgallery.domain.toFavouriteKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MediaAnalysisScheduler(
    context: Context,
    private val scope: CoroutineScope,
    private val mediaSource: MediaSource,
    private val ignoredFoldersSource: IgnoredFoldersSource,
    private val mediaAnalysisSource: MediaAnalysisSource,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("gallery_settings", Context.MODE_PRIVATE)
    private val enabled = MutableStateFlow(prefs.getBoolean(STARTED, false))

    init {
        scope.launch {
            enabled.filter { it }.first()
            combine(mediaSource.observeMediaItems(), ignoredFoldersSource.observeIgnoredBucketIds()) { media, ignored ->
                VisibilityUseCase.visibleItems(media, ignored, emptySet(), false)
            }.distinctUntilChanged().collect { visible ->
                if (visible.isEmpty()) return@collect
                val records = mediaAnalysisSource.read().associateBy { it.key }
                val sizeCounts = visible.asSequence().filter { it.sizeBytes > 0 }
                    .groupingBy { it.sizeBytes }.eachCount()
                val covered = visible.all { item ->
                    val record = records[item.toFavouriteKey()]
                    record.isCompleteFor(item, requiresContentHash = (sizeCounts[item.sizeBytes] ?: 0) > 1)
                }
                if (covered) return@collect

                MediaAnalysisWorker.enqueue(appContext)
            }
        }
    }

    fun activate() {
        if (enabled.value) return
        prefs.edit().putBoolean(STARTED, true).apply()
        enabled.value = true
    }

    companion object {
        private const val STARTED = "analysis_started"
    }
}
