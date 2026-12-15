package com.apkgallery

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class GalleryApp : Application(), ImageLoaderFactory {

    /** Lives for the whole process; owns the shared media snapshot's refresh worker. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var container: GalleryContainer
        private set

    /**
     * Still-only loader. No animated decoders are registered, so GIFs and
     * animated WebPs fall through to BitmapFactory's static first frame.
     * This is also Coil's singleton (the default for every AsyncImage), so
     * tiles, covers and inactive pages need no explicit loader argument.
     */
    val staticImageLoader: ImageLoader by lazy { buildImageLoader(animated = false) }

    /**
     * Animated loader. Only the active full-screen photo page uses it, so a
     * gif can never animate in a grid tile, a cover, or an inactive pager page.
     */
    val animatedImageLoader: ImageLoader by lazy { buildImageLoader(animated = true) }

    override fun onCreate() {
        super.onCreate()
        container = GalleryContainer(this, applicationScope)
    }

    override fun newImageLoader(): ImageLoader = staticImageLoader

    private fun buildImageLoader(animated: Boolean): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                // Video thumbnails are still frames in both loaders.
                add(VideoFrameDecoder.Factory())
                if (animated) {
                    // ImageDecoder handles GIF + animated WebP on 9+; Movie-based
                    // GifDecoder is the only animated option on Android 8.x.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        add(ImageDecoderDecoder.Factory())
                    } else {
                        add(GifDecoder.Factory())
                    }
                }
            }
            .crossfade(150)
            .memoryCache {
                // Keep the original 25% budget on the singleton only. Coil 2.7's
                // MemoryCacheService writes only BitmapDrawables, so animated
                // drawables are never cached here: a second 25% cache on the
                // animated loader would only duplicate still frames. Disabling
                // it cannot leak decoded animations and does not double the
                // app's total memory-cache allowance.
                if (animated) {
                    null
                } else {
                    MemoryCache.Builder(this)
                        .maxSizePercent(0.25)
                        .build()
                }
            }
            .build()
    }
}
