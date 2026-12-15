package com.apkgallery.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.imageLoader
import com.apkgallery.GalleryApp

/**
 * The animated loader for the active full-screen photo page. Only GalleryApp
 * registers the animated decoders; previews and test hosts are not GalleryApp,
 * so they fall back to Coil's singleton (a still first frame) instead of
 * crashing on a hard `Application` cast.
 */
@Composable
internal fun animatedImageLoader(): ImageLoader {
    val context = LocalContext.current
    return (context.applicationContext as? GalleryApp)?.animatedImageLoader
        ?: context.imageLoader
}
