package com.apkgallery.domain

import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * The read-only facts shown in the viewer's Info sheet. Every field is
 * nullable: a value is shown only when it was actually read and understood.
 * This is deliberately not part of [MediaItem] — details are read on demand,
 * not carried through the grid or stored in the database.
 */
data class MediaDetails(
    val name: String? = null,
    val album: String? = null,
    val path: String? = null,
    val sizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val dateAdded: Long? = null,
    val dateTaken: Long? = null,
    val camera: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val durationMs: Long? = null,
)

/** One labelled line in the Info sheet. Values are already display-ready. */
data class MediaDetailRow(val label: String, val value: String)

/**
 * Pure display rules for Media Details. Kept Android-free so the shape of
 * the sheet can be tested on the JVM; the date formatter is injectable so a
 * test never depends on the device's locale or time zone.
 */
object MediaDetailsFormatter {

    fun formatSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "${oneDecimal(kb)} KB"
        val mb = kb / 1024.0
        if (mb < 1024.0) return "${oneDecimal(mb)} MB"
        return "${oneDecimal(mb / 1024.0)} GB"
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatCoordinates(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.5f, %.5f", latitude, longitude)

    fun formatDate(epochMillis: Long): String =
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMillis))

    /** Rows in spec order; absent or unknown facts are omitted entirely. */
    fun rows(
        details: MediaDetails,
        dateFormatter: (Long) -> String = { formatDate(it) },
    ): List<MediaDetailRow> {
        val rows = mutableListOf<MediaDetailRow>()
        details.name?.blankToNull()?.let { rows += MediaDetailRow("Name", it) }
        details.album?.blankToNull()?.let { rows += MediaDetailRow("Album", it) }
        details.path?.blankToNull()?.let { rows += MediaDetailRow("Location", it) }
        details.sizeBytes?.takeIf { it >= 0L }?.let { rows += MediaDetailRow("Size", formatSize(it)) }
        val width = details.width
        val height = details.height
        if (width != null && height != null && width > 0 && height > 0) {
            rows += MediaDetailRow("Dimensions", "$width × $height")
        }
        details.dateAdded?.takeIf { it > 0L }?.let { rows += MediaDetailRow("Date added", dateFormatter(it)) }
        details.dateTaken?.takeIf { it > 0L }?.let { rows += MediaDetailRow("Date taken", dateFormatter(it)) }
        details.camera?.blankToNull()?.let { rows += MediaDetailRow("Camera", it) }
        val latitude = details.latitude
        val longitude = details.longitude
        if (latitude != null && longitude != null) {
            rows += MediaDetailRow("Coordinates", formatCoordinates(latitude, longitude))
        }
        details.durationMs?.takeIf { it > 0L }?.let { rows += MediaDetailRow("Duration", formatDuration(it)) }
        return rows
    }

    private fun oneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)

    private fun String.blankToNull(): String? = trim().takeIf { it.isNotEmpty() }
}
