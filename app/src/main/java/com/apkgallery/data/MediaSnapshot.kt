package com.apkgallery.data

import com.apkgallery.domain.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * One hot, shared snapshot of the media library.
 *
 * Refresh requests are conflated, so a burst of triggers (a MediaStore change
 * storm, or resume plus permission grant) collapses into the latest one.
 * Queries are serialized in a single coroutine: two queries never overlap, so
 * a slow earlier query can never emit after — and overwrite — a newer one.
 *
 * A failed query emits no replacement snapshot. Refresh invalidates the prior
 * record's purge authority immediately, so a later observer cannot reuse stale
 * completeness after a grant or selection transition.
 *
 * Until the first successful query there is no value at all — no artificial
 * empty snapshot — so startup keeps showing its loading state. A genuine empty
 * query does emit an empty list, preserving the real empty-library semantics.
 */
class MediaSnapshot(
    private val query: suspend () -> List<MediaItem>,
    scope: CoroutineScope,
    private val queryWithProvenance: (suspend () -> MediaSnapshotValue)? = null,
) {
    private val generation = AtomicLong(0)
    private val stateLock = Any()
    @Volatile private var latestValue: MediaSnapshotValue? = null
    @Volatile private var latestValueGeneration: Long = -1
    private val snapshot = MutableSharedFlow<MediaSnapshotValue>(
        replay = 1,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val refreshRequests = MutableSharedFlow<Unit>(
        // One slot total: replay keeps an early request (foreground / permission
        // grant) from being lost before the worker reaches collect(), and the
        // DROP_OLDEST policy conflates later bursts into a single pending refresh.
        replay = 1,
        extraBufferCapacity = 0,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    init {
        scope.launch {
            refreshRequests.collectLatest {
                val queryGeneration = generation.get()
                val value = try {
                    queryWithProvenance?.invoke() ?: MediaSnapshotValue(query())
                } catch (e: CancellationException) {
                    throw e
                } catch (_: RuntimeException) {
                    // Keep the last good snapshot when the provider cannot be read.
                    return@collectLatest
                }
                synchronized(stateLock) {
                    if (generation.get() == queryGeneration) {
                        latestValue = value
                        latestValueGeneration = queryGeneration
                        snapshot.tryEmit(value)
                    }
                }
            }
        }
    }

    fun observe(): Flow<MediaSnapshotValue> = snapshot.asSharedFlow()

    fun isCurrentForPurge(value: MediaSnapshotValue): Boolean = synchronized(stateLock) {
        value.completeFullVisibility && latestValue === value && generation.get() == latestValueGeneration
    }

    /** Non-blocking and safe to call from any thread. */
    fun refresh() {
        invalidateAuthority()
        refreshRequests.tryEmit(Unit)
    }

    fun invalidateAuthority() {
        synchronized(stateLock) {
            generation.incrementAndGet()
            latestValue?.let { prior ->
                val invalidated = prior.copy(completeFullVisibility = false)
                latestValue = invalidated
                snapshot.tryEmit(invalidated)
            }
        }
    }
}
