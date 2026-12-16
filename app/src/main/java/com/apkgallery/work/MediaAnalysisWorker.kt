package com.apkgallery.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.ExistingWorkPolicy
import androidx.work.Constraints
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import com.apkgallery.GalleryApp
import com.apkgallery.data.AndroidMediaSignatureReader
import com.apkgallery.domain.MediaAnalysisEngine
import com.apkgallery.domain.VisibilityUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.first

class MediaAnalysisWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val container = (applicationContext as GalleryApp).container
        engineMutex.withLock {
            val items = container.mediaSource.getMediaItems()
            val ignored = container.ignoredFoldersSource.observeIgnoredBucketIds().first()
            val visible = VisibilityUseCase.visibleItems(items, ignored, emptySet(), false)
            MediaAnalysisEngine(container.mediaAnalysisSource, AndroidMediaSignatureReader(applicationContext.contentResolver))
                .analyze(visible)
        }
        Result.success()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: SecurityException) {
        Result.retry()
    } catch (_: Exception) {
        Result.retry()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "media-analysis"
        internal val engineMutex = Mutex()
        internal val resetMutex = Mutex()

        suspend fun startOver(context: Context) {
            resetMutex.withLock {
                val appContext = context.applicationContext
                val manager = WorkManager.getInstance(appContext)
                manager.cancelUniqueWork(UNIQUE_WORK_NAME).await()
                engineMutex.withLock {
                    (appContext as GalleryApp).container.mediaAnalysisSource.clear()
                }
                enqueueLocked(appContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
            }
        }

        suspend fun enqueue(context: Context) {
            resetMutex.withLock { enqueueLocked(context.applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE) }
        }

        private suspend fun enqueueLocked(context: Context, policy: ExistingWorkPolicy) {
            val request = OneTimeWorkRequestBuilder<MediaAnalysisWorker>()
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_WORK_NAME, policy, request).await()
        }
    }
}
