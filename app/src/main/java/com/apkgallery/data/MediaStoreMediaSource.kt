package com.apkgallery.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.apkgallery.domain.MediaItem
import com.apkgallery.domain.MediaPaths
import com.apkgallery.domain.MediaAccess
import com.apkgallery.domain.MediaAccessResolver
import com.apkgallery.domain.MediaAccessTrustPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

internal fun requiredGalleryMediaPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO).let { base ->
            if (Build.VERSION.SDK_INT >= 34) base + Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED else base
        }
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

internal fun hasGalleryMediaPermission(context: Context): Boolean = currentMediaAccess(context) != MediaAccess.None

internal fun currentMediaAccess(context: Context): MediaAccess {
    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    val resolvedAccess = MediaAccessResolver.resolve(
        sdkInt = Build.VERSION.SDK_INT,
        hasLegacyStorage = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
            granted(Manifest.permission.READ_EXTERNAL_STORAGE),
        hasImages = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            granted(Manifest.permission.READ_MEDIA_IMAGES),
        hasVideos = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            granted(Manifest.permission.READ_MEDIA_VIDEO),
        hasSelectedPhotos = Build.VERSION.SDK_INT >= 34 &&
            granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED),
    )

    // Package metadata may list the selected-media permission because Android
    // adds it automatically. Only the actual runtime request path proves opt-in.
    val requestsSelectedPhotosOptIn = requiredGalleryMediaPermissions()
        .contains(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    return MediaAccessTrustPolicy.forStaleFavouritePurge(
        sdkInt = Build.VERSION.SDK_INT,
        resolvedAccess = resolvedAccess,
        requestsSelectedPhotosOptIn = requestsSelectedPhotosOptIn,
    )
}

class MediaStoreMediaSource(
    private val context: Context,
    applicationScope: CoroutineScope,
) : MediaSource {

    @Volatile private var adaptedRequestTrusted = false

    /** Trust API 34+ Full visibility only after this process receives the adapted request grant. */
    override fun recordAdaptedRequestResult(granted: Boolean) {
        adaptedRequestTrusted = granted
        if (!granted) snapshot.invalidateAuthority()
    }

    override fun isCurrentForPurge(snapshot: MediaSnapshotValue): Boolean =
        this.snapshot.isCurrentForPurge(snapshot) &&
            currentMediaAccess(context) == MediaAccess.Full &&
            (Build.VERSION.SDK_INT < 34 || adaptedRequestTrusted)

    private val snapshot = MediaSnapshot(
        query = { queryAllOnIo().items },
        scope = applicationScope,
        queryWithProvenance = ::querySnapshotOnIo,
    )

    // One observer instance serves both collections for the life of the app
    // process. Refresh signals can arrive from any thread.
    private val observer = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) {
            snapshot.refresh()
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            snapshot.refresh()
        }
    }

    init {
        val resolver = context.contentResolver
        resolver.registerContentObserver(imageCollectionUri(), true, observer)
        resolver.registerContentObserver(videoCollectionUri(), true, observer)
    }

    /** One-shot read, always off the main thread. */
    override suspend fun getMediaItems(): List<MediaItem> = queryAllOnIo().items

    override fun observeMediaItems(): Flow<List<MediaItem>> = snapshot.observe().map { it.items }
    override fun observeMediaSnapshots(): Flow<MediaSnapshotValue> = snapshot.observe()

    /** Refresh the shared snapshot (foreground/resume, initial permission grant). */
    fun refresh() {
        snapshot.refresh()
    }

    private suspend fun queryAllOnIo(): MediaSnapshotValue = querySnapshotOnIo()

    private suspend fun querySnapshotOnIo(): MediaSnapshotValue = withContext(Dispatchers.IO) {
        val access = currentMediaAccess(context)
        if (access == MediaAccess.None) throw SecurityException("Gallery media permission is missing")
        val items = mutableListOf<MediaItem>()
        var complete = true
        try { items.addAll(queryImages()) } catch (_: RuntimeException) { complete = false }
        if (access != MediaAccess.PhotosOnly) try { items.addAll(queryVideos()) } catch (_: RuntimeException) { complete = false }
        val afterAccess = currentMediaAccess(context)
        if (afterAccess == MediaAccess.None) throw SecurityException("Media access changed during query")
        // Android 14+ can report legacy grants while limiting the visible set.
        // Without a positively recorded adapted request/result in this process,
        // treat provenance as unknown and never purge from that query.
        MediaSnapshotValue(
            items,
            completeFullVisibility = complete && access == MediaAccess.Full &&
                afterAccess == MediaAccess.Full && (Build.VERSION.SDK_INT < 34 || adaptedRequestTrusted),
        )
    }

    private fun queryImages(): List<MediaItem> {
        val collection = imageCollectionUri()
        return queryCollection(collection, isVideo = false)
    }

    private fun queryVideos(): List<MediaItem> {
        val collection = videoCollectionUri()
        return queryCollection(collection, isVideo = true)
    }

    private fun imageCollectionUri(): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
    }

    private fun videoCollectionUri(): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
    }

    private fun queryCollection(collection: Uri, isVideo: Boolean): List<MediaItem> {
        val useRelativePath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val projections = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        if (useRelativePath) {
            projections.add(MediaStore.MediaColumns.RELATIVE_PATH)
        } else {
            @Suppress("DEPRECATION")
            projections.add(MediaStore.MediaColumns.DATA)
        }
        if (isVideo) {
            projections.add(MediaStore.Video.Media.DURATION)
        }

        val items = mutableListOf<MediaItem>()

        val cursor = context.contentResolver.query(
            collection,
            projections.toTypedArray(),
            null,
            null,
            "${MediaStore.MediaColumns.DATE_ADDED} DESC",
        ) ?: throw IllegalStateException("MediaStore returned no cursor for $collection")
        cursor.use {
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_ID)
            val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val pathCol = if (useRelativePath) {
                cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA)
            }
            val durationCol = if (isVideo) cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION) else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val mimeType = cursor.getString(mimeCol) ?: ""
                val dateAdded = cursor.getLong(dateCol) * 1000L
                val bucketId = cursor.getString(bucketIdCol) ?: ""
                val bucketDisplayName = cursor.getString(bucketNameCol) ?: ""
                val displayName = cursor.getString(displayNameCol) ?: ""
                val rawPath = cursor.getString(pathCol) ?: ""
                val path = if (useRelativePath) {
                    MediaPaths.deriveRelativeDirectory(rawPath)
                } else {
                    rawPath
                }
                val durationMs = if (isVideo && durationCol >= 0) cursor.getLong(durationCol) else 0L

                val uri = Uri.withAppendedPath(collection, id.toString()).toString()

                items.add(
                    MediaItem(
                        id = id,
                        uri = uri,
                        mimeType = mimeType,
                        dateAdded = dateAdded,
                        bucketId = bucketId,
                        bucketDisplayName = bucketDisplayName,
                        relativePath = path,
                        isVideo = isVideo,
                        durationMs = durationMs,
                        name = displayName,
                        sizeBytes = cursor.getLong(sizeCol),
                        dateModified = cursor.getLong(dateModifiedCol) * 1000L,
                    )
                )
            }
        }

        return items
    }
}
