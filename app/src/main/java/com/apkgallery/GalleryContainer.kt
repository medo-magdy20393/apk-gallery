package com.apkgallery

import android.content.Context
import com.apkgallery.data.AndroidMediaDetailsReader
import com.apkgallery.data.FavouritesSource
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.data.MediaDetailsReader
import com.apkgallery.data.MediaSource
import com.apkgallery.data.MediaStoreMediaSource
import com.apkgallery.data.MediaAnalysisSource
import com.apkgallery.data.RoomMediaAnalysisSource
import com.apkgallery.data.RoomFavouritesSource
import com.apkgallery.data.RoomIgnoredFoldersSource
import com.apkgallery.data.SharedPreferencesSettingsSource
import com.apkgallery.data.SettingsSource
import com.apkgallery.work.MediaAnalysisScheduler
import com.apkgallery.data.local.GalleryDatabase
import kotlinx.coroutines.CoroutineScope

/**
 * Constructs each seam exactly once for the whole app process. MainActivity
 * reads these instances instead of building seams inside composition; screens
 * still receive them as explicit parameters so UI tests can pass fakes, and
 * nothing is passed through navigation arguments.
 */
class GalleryContainer(
    context: Context,
    applicationScope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val database = GalleryDatabase.getInstance(appContext)
    private val mediaStoreSource = MediaStoreMediaSource(appContext, applicationScope)

    val mediaSource: MediaSource = mediaStoreSource
    val favouritesSource: FavouritesSource = RoomFavouritesSource(database.favouriteDao())
    val ignoredFoldersSource: IgnoredFoldersSource = RoomIgnoredFoldersSource(database.ignoredFolderDao())
    val mediaAnalysisSource: MediaAnalysisSource = RoomMediaAnalysisSource(database)
    val mediaDetailsReader: MediaDetailsReader = AndroidMediaDetailsReader(appContext)
    val settingsSource: SettingsSource = SharedPreferencesSettingsSource(
        appContext.getSharedPreferences("gallery_settings", Context.MODE_PRIVATE),
    )
    val mediaAnalysisScheduler = MediaAnalysisScheduler(
        appContext,
        applicationScope,
        mediaSource,
        ignoredFoldersSource,
        mediaAnalysisSource,
    )

    /** Refresh the shared snapshot on foreground/resume and on permission grant. */
    fun refreshMedia() {
        mediaStoreSource.refresh()
    }
}
