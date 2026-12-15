package com.apkgallery.ui.components

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.apkgallery.data.FavouritesSource
import com.apkgallery.domain.Album
import com.apkgallery.domain.AlbumsUseCase
import com.apkgallery.domain.CopyToAlbumUseCase
import com.apkgallery.domain.MediaItem
import com.apkgallery.domain.MediaPaths
import com.apkgallery.domain.toFavouriteKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal val LocalGallerySnackbar = androidx.compose.runtime.staticCompositionLocalOf<SnackbarHostState?> { null }
internal val LocalRootMediaActions = androidx.compose.runtime.staticCompositionLocalOf<MediaActions?> { null }

@Composable
internal fun rememberMediaActions(
    favouritesSource: FavouritesSource,
    snackbarHostState: SnackbarHostState? = LocalGallerySnackbar.current,
): MediaActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        pending?.complete(result.resultCode == Activity.RESULT_OK)
    }

    return remember(context, scope, favouritesSource, launcher) {
        MediaActions(context, scope, favouritesSource, snackbarHostState) { sender ->
            val response = CompletableDeferred<Boolean>()
            pending = response
            try {
                launcher.launch(IntentSenderRequest.Builder(sender).build())
                response.await()
            } finally {
                pending = null
            }
        }
    }
}

@Composable
internal fun galleryMediaActions(favouritesSource: FavouritesSource): MediaActions =
    LocalRootMediaActions.current ?: rememberMediaActions(favouritesSource)

internal class MediaActions(
    private val context: Context,
    private val scope: CoroutineScope,
    private val favouritesSource: FavouritesSource,
    private val snackbarHostState: SnackbarHostState?,
    private val requestConsent: suspend (IntentSender) -> Boolean,
) {
    private var busy = false
    private val resolver = context.contentResolver

    fun delete(items: List<MediaItem>, onComplete: () -> Unit) {
        runAction(items, "Deleted", onComplete) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val request = MediaStore.createTrashRequest(resolver, items.map { Uri.parse(it.uri) }, true)
                if (!requestConsent(request.intentSender)) return@runAction null
                removeFavourites(items)
                showMessage("Moved to Trash. Items are removed after 30 days")
                items.size
            } else {
                applyToItems(items) { item ->
                    val count = resolver.delete(Uri.parse(item.uri), null, null)
                    if (count > 0) removeFavourites(listOf(item))
                    count > 0
                }
            }
        }
    }

    fun move(items: List<MediaItem>, album: Album, onComplete: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            showMessage("Moving items requires Android 10 or later")
            return
        }
        runAction(items, "Moved", onComplete) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val request = MediaStore.createWriteRequest(resolver, items.map { Uri.parse(it.uri) })
                if (!requestConsent(request.intentSender)) return@runAction null
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.RELATIVE_PATH, MediaPaths.deriveRelativeDirectory(album.cover.relativePath))
            }
            applyToItems(items) { item ->
                resolver.update(Uri.parse(item.uri), values, null, null) > 0
            }
        }
    }

    private fun runAction(
        items: List<MediaItem>,
        completedVerb: String,
        onComplete: () -> Unit,
        action: suspend () -> Int?,
    ) {
        if (busy || items.isEmpty()) return
        busy = true
        scope.launch {
            val succeeded = try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                showMessage("Couldn't complete the media request")
                return@launch
            } finally {
                busy = false
            }
            if (succeeded == null) return@launch
            if (succeeded < items.size) {
                showMessage("$completedVerb $succeeded of ${items.size} items")
            }
            if (succeeded > 0) onComplete()
        }
    }

    // Only Android 10 grants consent per item. Retry once after approval,
    // then continue even if the provider still refuses that item.
    private suspend fun applyToItems(
        items: List<MediaItem>,
        change: suspend (MediaItem) -> Boolean,
    ): Int {
        var succeeded = 0
        for (item in items) {
            val changed = try {
                withContext(Dispatchers.IO) { change(item) }
            } catch (e: SecurityException) {
                val sender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.R
                ) recoverableConsentSender(e) else null
                if (sender == null) continue
                if (!requestConsent(sender)) break
                try {
                    withContext(Dispatchers.IO) { change(item) }
                } catch (_: SecurityException) {
                    false
                } catch (_: IllegalArgumentException) {
                    false
                }
            } catch (_: IllegalArgumentException) {
                false
            }
            if (changed) succeeded++
        }
        return succeeded
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun recoverableConsentSender(error: SecurityException): IntentSender? =
        (error as? RecoverableSecurityException)?.userAction?.actionIntent?.intentSender

    private suspend fun removeFavourites(deleted: List<MediaItem>) {
        // The last deletion can immediately remove this grid from composition.
        withContext(NonCancellable + Dispatchers.IO) {
            try {
                favouritesSource.remove(deleted.map { it.toFavouriteKey() })
            } catch (_: android.database.SQLException) {
                withContext(Dispatchers.Main) { showMessage("Couldn't update Favourites") }
            }
        }
    }

    fun share(item: MediaItem) {
        val uri = Uri.parse(item.uri)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
        }
        launchShare(intent)
    }

    // The bulk bar uses SEND_MULTIPLE even when only one tile is selected.
    fun share(items: List<MediaItem>, onLaunched: () -> Unit) {
        if (items.isEmpty()) return
        val uris = items.map { Uri.parse(it.uri) }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = items.map { it.mimeType }.distinct().singleOrNull() ?: "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            clipData = ClipData.newRawUri(null, uris.first()).apply {
                uris.drop(1).forEach { addItem(ClipData.Item(it)) }
            }
        }
        if (launchShare(intent)) onLaunched()
    }

    private fun launchShare(intent: Intent): Boolean {
        if (busy) return false
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return try {
            context.startActivity(Intent.createChooser(intent, null))
            true
        } catch (_: SecurityException) {
            showMessage("Couldn't share these items")
            false
        } catch (_: ActivityNotFoundException) {
            showMessage("No app can share these items")
            false
        }
    }

    fun edit(item: MediaItem) {
        if (busy) return
        val mimeType = item.mimeType.ifBlank { if (item.isVideo) "video/*" else "image/*" }
        launchChooser(
            context = context,
            action = Intent.ACTION_EDIT,
            uri = Uri.parse(item.uri),
            mimeType = mimeType,
            clipLabel = "photo",
            notFoundMessage = "No app can edit this photo",
            failedMessage = "Couldn't open this photo for editing",
        )
    }

    fun setAs(item: MediaItem) {
        if (busy) return
        if (item.isVideo) {
            showMessage("Set as is only available for photos")
            return
        }
        val mimeType = item.mimeType.ifBlank { "image/*" }
        launchChooser(
            context = context,
            action = Intent.ACTION_ATTACH_DATA,
            uri = Uri.parse(item.uri),
            mimeType = mimeType,
            clipLabel = "photo",
            notFoundMessage = "No app can set this photo",
            failedMessage = "Couldn't set this photo",
            requireHandler = true,
        )
    }

    /**
     * Copies one Media Item into [album] without touching the original or its
     * Favourite record. The new row is pending while bytes stream, published
     * only on success, and deleted again if a step fails or the coroutine is
     * cancelled — a failed copy never leaves an orphan row behind. The copy
     * gets a fresh MediaStore ID and today's date-added, so it lands in
     * today's Date Group of the target Album.
     */
    fun copy(item: MediaItem, album: Album, onComplete: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            showMessage("Copying items requires Android 10 or later")
            return
        }
        if (busy) return
        busy = true
        scope.launch {
            var pendingUri: Uri? = null
            var published = false
            try {
                val inserted = withContext(Dispatchers.IO) {
                    val relativePath = destinationMetadata(album)
                    resolver.insert(copyCollection(item), copyValues(item, relativePath))?.also {
                        // Record ownership in the same block as the physical insert. A
                        // prompt cancellation of withContext must not lose this URI.
                        pendingUri = it
                    }
                }
                if (inserted == null) {
                    showMessage("Couldn't copy this item")
                    return@launch
                }
                withContext(Dispatchers.IO) {
                    val coroutineContext = currentCoroutineContext()
                    val source = resolver.openInputStream(Uri.parse(item.uri))
                        ?: throw IllegalStateException("Couldn't open the original")
                    source.use { input ->
                        val output = resolver.openOutputStream(inserted)
                            ?: throw IllegalStateException("Couldn't open the copy destination")
                        output.use { out ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                coroutineContext.ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                out.write(buffer, 0, count)
                            }
                        }
                    }
                }
                withContext(Dispatchers.IO) {
                    currentCoroutineContext().ensureActive()
                    val publishedValues = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    if (resolver.update(inserted, publishedValues, null, null) <= 0) {
                        throw IllegalStateException("Couldn't publish the copy")
                    }
                    // Publication is the commit point; record it beside update.
                    published = true
                }
                showMessage("Copied to album")
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                showMessage("Couldn't copy this item")
            } finally {
                val orphan = pendingUri
                if (!published && orphan != null) {
                    // NonCancellable: a cancelled copy must still delete its
                    // pending row instead of leaving an invisible orphan.
                    withContext(NonCancellable + Dispatchers.IO) {
                        try {
                            resolver.delete(orphan, null, null)
                        } catch (_: Exception) {
                        }
                    }
                }
                busy = false
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun copyCollection(item: MediaItem): Uri {
        return if (item.isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun copyValues(item: MediaItem, relativePath: String): ContentValues {
        val sourceName = sourceDisplayName(Uri.parse(item.uri))
        return ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            put(
                MediaStore.MediaColumns.DISPLAY_NAME,
                CopyToAlbumUseCase.displayName(sourceName, item.isVideo),
            )
            put(
                MediaStore.MediaColumns.MIME_TYPE,
                item.mimeType.ifBlank { if (item.isVideo) "video/mp4" else "image/jpeg" },
            )
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun destinationMetadata(album: Album): String {
        val cursor = resolver.query(
            Uri.parse(album.cover.uri),
            arrayOf(MediaStore.MediaColumns.VOLUME_NAME, MediaStore.MediaColumns.RELATIVE_PATH),
            null,
            null,
            null,
        ) ?: throw IllegalStateException("Couldn't read the target album")
        return cursor.use {
            val volumeColumn = it.getColumnIndex(MediaStore.MediaColumns.VOLUME_NAME)
            val pathColumn = it.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            if (volumeColumn < 0 || pathColumn < 0 || !it.moveToFirst()) {
                throw IllegalStateException("Couldn't read the target album")
            }
            val volumeName = it.getString(volumeColumn)
                ?: throw IllegalStateException("Couldn't read the target album")
            CopyToAlbumUseCase.destinationRelativePath(
                volumeName,
                it.getString(pathColumn),
            )
        }
    }

    private fun sourceDisplayName(uri: Uri): String? = try {
        val cursor = resolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )
        cursor?.use {
            val index = it.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            if (index >= 0 && it.moveToFirst()) it.getString(index) else null
        }
    } catch (_: Exception) {
        null
    }

    private fun showMessage(message: String) {
        if (snackbarHostState == null) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        else scope.launch { snackbarHostState.showSnackbar(message) }
    }
}

// Editors and set-as targets consume the original and must request their own
// access. Try with a read grant first, then without one — the same safe
// fallback Edit has always used — and toast when nothing can handle the item.
private fun launchChooser(
    context: Context,
    action: String,
    uri: Uri,
    mimeType: String,
    clipLabel: String,
    notFoundMessage: String,
    failedMessage: String,
    requireHandler: Boolean = false,
) {
    val grantVariants = intArrayOf(
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
        0,
    )
    for (flags in grantVariants) {
        val intent = Intent(action).apply {
            // setData() and setType() clear each other; setDataAndType is
            // required or the target receives getData() == null and quits.
            setDataAndType(uri, mimeType)
            clipData = ClipData.newRawUri(clipLabel, uri)
            addFlags(flags)
        }
        if (requireHandler && context.packageManager.resolveActivity(
                intent,
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
            ) == null
        ) {
            Toast.makeText(context, notFoundMessage, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            context.startActivity(Intent.createChooser(intent, null))
            return
        } catch (_: SecurityException) {
            // This grant isn't permitted here; try the weaker variant.
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, notFoundMessage, Toast.LENGTH_SHORT).show()
            return
        }
    }
    Toast.makeText(context, failedMessage, Toast.LENGTH_SHORT).show()
}

@Composable
internal fun MoveToAlbumDialog(
    items: List<MediaItem>,
    allItems: List<MediaItem>,
    onPick: (Album) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Move to album",
) {
    val albums = remember(allItems, items) {
        val sourceBucket = items.map { it.bucketId }.distinct().singleOrNull()
        AlbumsUseCase.deriveAlbums(allItems).filter { it.bucketId != sourceBucket }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (albums.isEmpty()) {
                Text("No other albums available.")
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(albums, key = { it.bucketId }) { album ->
                        TextButton(
                            onClick = { onPick(album) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(album.name)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
