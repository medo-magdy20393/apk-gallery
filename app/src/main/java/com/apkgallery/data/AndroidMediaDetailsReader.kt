package com.apkgallery.data

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.apkgallery.domain.MediaDetails
import com.apkgallery.domain.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * The Android side of the Info sheet: a per-item MediaStore query for the
 * basics and an EXIF pass over a content stream for taken/camera/GPS. Every
 * read happens on IO, every cursor and stream is closed, and any single
 * missing or unreadable field simply yields null rather than failing the
 * whole sheet. Nothing here is logged — paths and coordinates are sensitive.
 */
class AndroidMediaDetailsReader(private val context: Context) : MediaDetailsReader {

    override suspend fun read(item: MediaItem): MediaDetails = withContext(Dispatchers.IO) {
        val queried = queryColumns(item)
        // EXIF lives in photo streams. Reading a whole video into ExifInterface
        // just to find nothing would be wasteful and risky on large files.
        val exif = if (item.isVideo) ExifFacts.Empty else readExif(item)
        MediaDetails(
            name = queried.name,
            album = item.bucketDisplayName.trim().takeIf { it.isNotEmpty() },
            // DATA is not granted on every Android version. Fall back to the
            // relative directory we already read for the grid; if neither is
            // readable, omit the Location row entirely.
            path = queried.path ?: item.relativePath.trim().takeIf { it.isNotEmpty() },
            sizeBytes = queried.size,
            width = queried.width,
            height = queried.height,
            dateAdded = item.dateAdded.takeIf { it > 0L } ?: queried.dateAdded,
            dateTaken = exif.dateTaken ?: queried.dateTaken,
            camera = exif.camera,
            latitude = exif.latitude,
            longitude = exif.longitude,
            // Only a Video can have a duration. Even if a stale Media Item
            // carried one, a Photo must never show a Duration row.
            durationMs = if (item.isVideo) {
                item.durationMs.takeIf { it > 0L } ?: queried.duration
            } else {
                null
            },
        )
    }

    private fun queryColumns(item: MediaItem): Queried {
        val uri = parseUri(item) ?: return Queried.Empty
        val projection = MediaDetailsQuery.projection(item.isVideo)
        query(uri, projection)?.let { cursor ->
            readCursor(cursor, readDuration = item.isVideo)?.let { return it }
        }
        // An optional column can be missing on an OEM build even where AOSP has
        // it. Retry with the basics alone so a missing width, date taken or
        // duration can never throw away the name, size and path as well.
        if (!projection.contentEquals(MediaDetailsQuery.basicsOnly)) {
            query(uri, MediaDetailsQuery.basicsOnly)?.let { cursor ->
                return readCursor(cursor, readDuration = false) ?: Queried.Empty
            }
        }
        return Queried.Empty
    }

    private fun query(uri: Uri, projection: Array<String>): android.database.Cursor? =
        try {
            context.contentResolver.query(uri, projection, null, null, null)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    @Suppress("DEPRECATION")
    private fun readCursor(
        cursor: android.database.Cursor,
        readDuration: Boolean,
    ): Queried? =
        try {
            cursor.use { c ->
                if (!c.moveToFirst()) return@use null
                Queried(
                    name = c.text(MediaStore.MediaColumns.DISPLAY_NAME),
                    path = c.text(MediaStore.MediaColumns.DATA),
                    size = c.positiveLong(MediaStore.MediaColumns.SIZE),
                    width = c.positiveInt(MediaDetailsQuery.WIDTH_COLUMN),
                    height = c.positiveInt(MediaDetailsQuery.HEIGHT_COLUMN),
                    dateAdded = c.positiveLong(MediaStore.MediaColumns.DATE_ADDED)?.let { it * 1000L },
                    dateTaken = c.positiveLong(MediaDetailsQuery.DATE_TAKEN_COLUMN),
                    // Photos never ask for this column; reading it anyway would
                    // discard every basic field on providers without it.
                    duration = if (readDuration) {
                        c.positiveLong(MediaStore.Video.Media.DURATION)
                    } else {
                        null
                    },
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Row disappeared, permissions changed mid-read, column type
            // unexpected: let the caller retry with the basics-only projection.
            null
        }

    private fun readExif(item: MediaItem): ExifFacts {
        val uri = parseUri(item) ?: return ExifFacts.Empty
        val stream = try {
            context.contentResolver.openInputStream(uri)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return ExifFacts.Empty
        return try {
            stream.use { input ->
                val exif = try {
                    ExifInterface(input)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    return ExifFacts.Empty
                }
                val latLong = exif.getLatLong()
                ExifFacts(
                    dateTaken = parseExifDate(
                        exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                            ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                            ?: exif.getAttribute(ExifInterface.TAG_DATETIME),
                    ),
                    camera = listOf(
                        exif.getAttribute(ExifInterface.TAG_MAKE),
                        exif.getAttribute(ExifInterface.TAG_MODEL),
                    )
                        .mapNotNull { it?.trim()?.takeIf { value -> value.isNotEmpty() } }
                        .distinct()
                        .joinToString(" ")
                        .takeIf { it.isNotEmpty() },
                    // When the system withholds GPS (e.g. no location access
                    // on Android 10+), the stream has no tags and both are null.
                    latitude = latLong?.getOrNull(0)?.toDouble(),
                    longitude = latLong?.getOrNull(1)?.toDouble(),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ExifFacts.Empty
        }
    }

    private fun parseUri(item: MediaItem): Uri? =
        try {
            Uri.parse(item.uri).takeIf { it.scheme != null }
        } catch (_: Exception) {
            null
        }

    private fun parseExifDate(raw: String?): Long? {
        // EXIF ASCII values can be padded with NUL bytes after the timestamp.
        val cleaned = raw?.trim()?.trim('\u0000')?.trim()
        if (cleaned.isNullOrBlank()) return null
        return try {
            val format = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
            format.isLenient = false
            format.parse(cleaned)?.time?.takeIf { it > 0L }
        } catch (_: Exception) {
            null
        }
    }

    private data class Queried(
        val name: String?,
        val path: String?,
        val size: Long?,
        val width: Int?,
        val height: Int?,
        val dateAdded: Long?,
        val dateTaken: Long?,
        val duration: Long?,
    ) {
        companion object {
            val Empty = Queried(null, null, null, null, null, null, null, null)
        }
    }

    private data class ExifFacts(
        val dateTaken: Long?,
        val camera: String?,
        val latitude: Double?,
        val longitude: Double?,
    ) {
        companion object {
            val Empty = ExifFacts(null, null, null, null)
        }
    }
}

/**
 * The per-item MediaStore projections. Duration belongs only in the video
 * projection: Android 8's images view has no duration column, so asking for it
 * on a photo makes the whole query fail and drops name, size and dimensions
 * with it (AOSP MediaProvider, android-8.0.0_r1, images view).
 *
 * The column names below are spelled out because MediaStore.MediaColumns only
 * published DATE_TAKEN / WIDTH / HEIGHT in API 29, while these names are
 * present in both the images and video views as far back as Android 8.
 */
internal object MediaDetailsQuery {
    const val DATE_TAKEN_COLUMN = "datetaken"
    const val WIDTH_COLUMN = "width"
    const val HEIGHT_COLUMN = "height"

    @Suppress("DEPRECATION")
    val basicsOnly: Array<String> = arrayOf(
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.SIZE,
        MediaStore.MediaColumns.DATA,
        MediaStore.MediaColumns.DATE_ADDED,
    )

    private val optional: Array<String> = arrayOf(
        WIDTH_COLUMN,
        HEIGHT_COLUMN,
        DATE_TAKEN_COLUMN,
    )

    val photoProjection: Array<String> = basicsOnly + optional

    val videoProjection: Array<String> = photoProjection + MediaStore.Video.Media.DURATION

    fun projection(isVideo: Boolean): Array<String> =
        if (isVideo) videoProjection else photoProjection
}

private fun android.database.Cursor.text(column: String): String? {
    val index = getColumnIndex(column)
    if (index < 0 || isNull(index)) return null
    return getString(index)?.trim()?.takeIf { it.isNotEmpty() }
}

private fun android.database.Cursor.positiveLong(column: String): Long? {
    val index = getColumnIndex(column)
    if (index < 0 || isNull(index)) return null
    return getLong(index).takeIf { it > 0L }
}

private fun android.database.Cursor.positiveInt(column: String): Int? {
    val index = getColumnIndex(column)
    if (index < 0 || isNull(index)) return null
    return getInt(index).takeIf { it > 0 }
}
