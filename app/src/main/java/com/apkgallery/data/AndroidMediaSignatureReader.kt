package com.apkgallery.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.apkgallery.domain.MediaItem
import com.apkgallery.domain.MediaSignatureReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

class AndroidMediaSignatureReader(private val contentResolver: ContentResolver) : MediaSignatureReader {
    constructor(context: Context) : this(context.contentResolver)

    override suspend fun sha256(item: MediaItem): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        val uri = Uri.parse(item.uri)
        val input = contentResolver.openInputStream(uri) ?: error("Unable to open ${item.uri}")
        input.use { stream ->
            while (true) {
                coroutineContext.ensureActive()
                val count = stream.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    override suspend fun differenceHash(item: MediaItem): Long = withContext(Dispatchers.IO) {
        val uri = Uri.parse(item.uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsInput = contentResolver.openInputStream(uri) ?: error("Unable to open ${item.uri} for bounds")
        boundsInput.use { BitmapFactory.decodeStream(it, null, bounds) }
        check(bounds.outWidth > 0 && bounds.outHeight > 0) { "Invalid image bounds for ${item.uri}" }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, TARGET_SIZE)
        }
        val decodeInput = contentResolver.openInputStream(uri) ?: error("Unable to open ${item.uri} for decode")
        val decoded = decodeInput.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("Bitmap decode failed for ${item.uri}")
        var small: Bitmap? = null
        try {
            small = Bitmap.createScaledBitmap(decoded, 9, 8, true)
            var hash = 0L
            var bit = 0
            for (y in 0 until 8) for (x in 0 until 8) {
                val left = luminance(small.getPixel(x, y))
                val right = luminance(small.getPixel(x + 1, y))
                if (left > right) hash = hash or (1L shl bit)
                bit++
            }
            hash
        } finally {
            if (small !== decoded) small?.recycle()
            decoded.recycle()
        }
    }

    private fun sampleSizeFor(width: Int, height: Int, target: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= target && height / (sample * 2) >= target) sample *= 2
        return sample
    }

    private fun luminance(color: Int): Int =
        (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000

    private companion object { const val TARGET_SIZE = 128 }
}
