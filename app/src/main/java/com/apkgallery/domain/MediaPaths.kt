package com.apkgallery.domain

/**
 * Shared helper for deriving a MediaStore RELATIVE_PATH-style directory
 * (e.g. "DCIM/Camera/") from whatever path string a [MediaItem] carries.
 *
 * On Android 10+ the media source stores the real RELATIVE_PATH already, so
 * this is just normalization. On older releases it stores the absolute
 * filesystem path, from which the volume-relative directory is recovered
 * with the "/0/" heuristic, falling back to the last two segments.
 */
object MediaPaths {

    fun deriveRelativeDirectory(path: String): String {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return "DCIM/"
        if (!trimmed.startsWith("/")) {
            return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        }
        val dirPart = trimmed.substringBeforeLast('/')
        val idx = dirPart.indexOf("/0/")
        if (idx >= 0) {
            return dirPart.substring(idx + 3) + "/"
        }
        val parts = dirPart.split('/').filter { it.isNotEmpty() }
        return if (parts.size >= 2) {
            "${parts[parts.size - 2]}/${parts[parts.size - 1]}/"
        } else {
            "DCIM/"
        }
    }
}
