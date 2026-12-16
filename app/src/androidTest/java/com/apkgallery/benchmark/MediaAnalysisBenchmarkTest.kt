package com.apkgallery.benchmark

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedInputStream
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
class MediaAnalysisBenchmarkTest {
    private data class SeedImage(val uri: android.net.Uri, val name: String)

    @Test
    fun benchmarkSeedMediaAnalysis() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        assumeTrue("Pass runMediaAnalysisBenchmark=true to opt in", args.getString("runMediaAnalysisBenchmark") == "true")
        val context = instrumentation.targetContext
        val images = querySeedImages(context)
        assertTrue("No GalleryV2Seed images found; load the fixture before opting in", images.isNotEmpty())

        val batteryBefore = batteryTemperatureC(context)
        var totalBytes = 0L
        var hashNanos = 0L
        var sampledBitmapDecodeNanos = 0L
        var sampledThumbnailNanos = 0L
        var dHashNanos = 0L
        var hashCount = 0
        var decodedCount = 0
        var thumbnailCount = 0
        var dHashCount = 0
        var dHashXor = 0L
        val digest = MessageDigest.getInstance("SHA-256")

        images.forEachIndexed { index, image ->
            val hashStart = System.nanoTime()
            var bytes = 0L
            context.contentResolver.openInputStream(image.uri)?.use { input ->
                BufferedInputStream(input).use { stream ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = stream.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                        bytes += count
                    }
                }
            } ?: error("Unable to open ${image.name} for SHA-256")
            digest.digest()
            hashNanos += System.nanoTime() - hashStart
            totalBytes += bytes
            hashCount++

            if (index % SAMPLE_EVERY == 0) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                val boundsInput = requireNotNull(context.contentResolver.openInputStream(image.uri)) {
                    "Unable to open ${image.name} for decode bounds"
                }
                boundsInput.use { BitmapFactory.decodeStream(it, null, bounds) }
                check(bounds.outWidth > 0 && bounds.outHeight > 0) { "Invalid image bounds for ${image.name}" }
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, TARGET_SIZE)
                }
                // Pixel decode is timed separately from bounds probing; operations run in fixed order per sampled item.
                val decodeStartPixels = System.nanoTime()
                val decoded = context.contentResolver.openInputStream(image.uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    ?: error("Bitmap decode failed for ${image.name}")
                sampledBitmapDecodeNanos += System.nanoTime() - decodeStartPixels
                decodedCount++
                val bounded = Bitmap.createScaledBitmap(decoded, TARGET_SIZE, TARGET_SIZE, true)
                if (bounded !== decoded) decoded.recycle()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val thumbnailStart = System.nanoTime()
                    val thumbnail = context.contentResolver.loadThumbnail(image.uri, Size(TARGET_SIZE, TARGET_SIZE), null)
                    check(thumbnail.width <= TARGET_SIZE && thumbnail.height <= TARGET_SIZE)
                    thumbnail.recycle()
                    sampledThumbnailNanos += System.nanoTime() - thumbnailStart
                    thumbnailCount++
                }

                val dHashStart = System.nanoTime()
                val hash = differenceHash(bounded)
                dHashXor = dHashXor xor hash
                dHashNanos += System.nanoTime() - dHashStart
                bounded.recycle()
                dHashCount++
            }
        }

        val batteryAfter = batteryTemperatureC(context)
        fun status(key: String, value: Any?) = instrumentation.sendStatus(0, BundleCompat.of(key, value?.toString() ?: "unavailable"))
        status("media_analysis_status", "complete")
        status("seed_images_found", images.size)
        status("sha256_images_hashed", hashCount)
        status("sha256_total_bytes", totalBytes)
        status("sha256_total_ns", hashNanos)
        status("sha256_mib_per_second", if (hashNanos > 0) totalBytes * 1_000_000_000.0 / hashNanos / (1024.0 * 1024.0) else 0.0)
        status("bitmap_decode_sample_count", decodedCount)
        status("bitmap_decode_total_ns", sampledBitmapDecodeNanos)
        status("bitmap_decode_mean_ns", mean(sampledBitmapDecodeNanos, decodedCount))
        status("load_thumbnail_sample_count", thumbnailCount)
        status("load_thumbnail_total_ns", sampledThumbnailNanos)
        status("load_thumbnail_mean_ns", mean(sampledThumbnailNanos, thumbnailCount))
        status("dhash_sample_count", dHashCount)
        status("dhash_xor", dHashXor)
        status("dhash_total_ns", dHashNanos)
        status("dhash_mean_ns", mean(dHashNanos, dHashCount))
        status("battery_temperature_before_c", batteryBefore)
        status("battery_temperature_after_c", batteryAfter)
    }

    private fun querySeedImages(context: Context): List<SeedImage> {
        val result = mutableListOf<SeedImage>()
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val projection = if (modern) arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.RELATIVE_PATH)
            else arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.DATA)
        val selection = if (modern) "${MediaStore.Images.Media.RELATIVE_PATH}=?" else null
        val selectionArgs = if (modern) arrayOf(SEED_RELATIVE_PATH) else null
        context.contentResolver.query(collection, projection, selection, selectionArgs, null)?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val pathIndex = if (modern) cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH) else -1
            val dataIndex = if (!modern) cursor.getColumnIndex(MediaStore.Images.Media.DATA) else -1
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIndex) ?: continue
                if (!SEED_FILE.matches(name)) continue
                val selected = if (modern) {
                    pathIndex >= 0 && cursor.getString(pathIndex) == SEED_RELATIVE_PATH
                } else {
                    dataIndex >= 0 && cursor.getString(dataIndex)?.replace('\\', '/')?.endsWith("/Pictures/GalleryV2Seed/$name") == true &&
                        true
                }
                if (selected) result += SeedImage(
                    android.content.ContentUris.withAppendedId(collection, cursor.getLong(idIndex)), name
                )
            }
        }
        assertEquals("Seed filenames must be unique", result.size, result.map { it.name }.toSet().size)
        assertEquals("Expected one external volume", 1, result.map { it.uri.authority }.toSet().size)
        return result
    }

    private fun sampleSizeFor(width: Int, height: Int, target: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= target && height / (sample * 2) >= target) sample *= 2
        return sample
    }

    private fun differenceHash(bitmap: android.graphics.Bitmap): Long {
        val width = 9
        val height = 8
        val small = Bitmap.createScaledBitmap(bitmap, width, height, true)
        var hash = 0L
        var bit = 0
        for (y in 0 until height) {
            for (x in 0 until width - 1) {
                val left = luminance(small.getPixel(x, y))
                val right = luminance(small.getPixel(x + 1, y))
                if (left > right) hash = hash or (1L shl bit)
                bit++
            }
        }
        if (small !== bitmap) small.recycle()
        return hash
    }

    private fun luminance(color: Int): Int =
        (android.graphics.Color.red(color) * 299 + android.graphics.Color.green(color) * 587 +
            android.graphics.Color.blue(color) * 114) / 1000

    private fun batteryTemperatureC(context: Context): Double? {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val tenths = intent.getIntExtra("temperature", Int.MIN_VALUE)
        return if (tenths == Int.MIN_VALUE) null else tenths / 10.0
    }

    private fun mean(total: Long, count: Int): Double = if (count > 0) total.toDouble() / count else 0.0

    private object BundleCompat {
        fun of(key: String, value: String) = android.os.Bundle().apply { putString(key, value) }
    }

    companion object {
        private const val SAMPLE_EVERY = 25
        private const val TARGET_SIZE = 128
        private const val SEED_RELATIVE_PATH = "Pictures/GalleryV2Seed/"
        private val SEED_FILE = Regex("(?:src|exact|near)_\\d{5}\\.jpg")
    }
}
