package com.apkgallery

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import com.apkgallery.data.currentMediaAccess
import com.apkgallery.data.requiredGalleryMediaPermissions
import com.apkgallery.domain.MediaAccess
import com.apkgallery.ui.components.LocalRootMediaActions
import com.apkgallery.ui.components.rememberMediaActions
import com.apkgallery.ui.navigation.GalleryNavHost
import com.apkgallery.ui.screens.LocalMediaDetailsReader
import com.apkgallery.ui.screens.PermissionScreen
import com.apkgallery.ui.theme.GalleryTheme
import com.apkgallery.work.MediaAnalysisWorker

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val container = (application as GalleryApp).container

        setContent {
            GalleryTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val snackbarHostState = remember { SnackbarHostState() }
                    // Keep the consent launcher and its scope above navigation so a
                    // final-item action can finish after its route leaves composition.
                    val rootMediaActions = rememberMediaActions(
                        container.favouritesSource,
                        snackbarHostState,
                    )

                    Box(Modifier.fillMaxSize()) {
                        var access by remember { mutableStateOf(currentMediaAccess(this@MainActivity)) }
                        var managingVideoAccess by rememberSaveable { mutableStateOf(false) }
                        val permissionPrefs = remember {
                            getSharedPreferences("media_permissions", MODE_PRIVATE)
                        }
                        var videoPermissionBlockedBeforeRequest by rememberSaveable {
                            mutableStateOf(false)
                        }
                        var videoPermissionPreviouslyRequested by rememberSaveable {
                            mutableStateOf(permissionPrefs.getBoolean("video_requested", false))
                        }

                        val lifecycleOwner = LocalLifecycleOwner.current
                        DisposableEffect(lifecycleOwner) {
                            val observer = LifecycleEventObserver { _, event ->
                                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                                    access = currentMediaAccess(this@MainActivity)
                                    container.refreshMedia()
                                } else if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
                                    container.mediaSource.recordAdaptedRequestResult(false)
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                        }

                        var adaptedRequestInFlight by rememberSaveable { mutableStateOf(false) }
                        val permissionLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.RequestMultiplePermissions(),
                        ) { result ->
                            if (adaptedRequestInFlight && android.os.Build.VERSION.SDK_INT >= 34) {
                                container.mediaSource.recordAdaptedRequestResult(
                                    result.containsKey(android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) &&
                                        result[android.Manifest.permission.READ_MEDIA_IMAGES] == true &&
                                        result[android.Manifest.permission.READ_MEDIA_VIDEO] == true &&
                                        currentMediaAccess(this@MainActivity) == MediaAccess.Full,
                                )
                            }
                            adaptedRequestInFlight = false
                            access = currentMediaAccess(this@MainActivity)
                            container.refreshMedia()
                            val videoDenied = managingVideoAccess &&
                                result[android.Manifest.permission.READ_MEDIA_VIDEO] != true
                            if (videoDenied && videoPermissionBlockedBeforeRequest) openAppSettings()
                            managingVideoAccess = false
                            videoPermissionBlockedBeforeRequest = false
                        }
                        val launchMediaPermissionRequest = {
                            adaptedRequestInFlight = android.os.Build.VERSION.SDK_INT >= 34
                            container.mediaSource.recordAdaptedRequestResult(false)
                            container.refreshMedia()
                            permissionLauncher.launch(requiredGalleryMediaPermissions())
                        }

                        if (access != MediaAccess.None) {
                            androidx.compose.runtime.CompositionLocalProvider(
                                com.apkgallery.ui.components.LocalGallerySnackbar provides snackbarHostState,
                                LocalRootMediaActions provides rootMediaActions,
                                LocalMediaDetailsReader provides container.mediaDetailsReader,
                            ) {
                                GalleryNavHost(
                                    mediaSource = container.mediaSource,
                                    favouritesSource = container.favouritesSource,
                                    ignoredFoldersSource = container.ignoredFoldersSource,
                                    settingsSource = container.settingsSource,
                                    mediaAccess = access,
                                    onManageMediaAccess = {
                                        if (access == MediaAccess.SelectedPhotos) {
                                            launchMediaPermissionRequest()
                                        } else {
                                            managingVideoAccess = true
                                            videoPermissionPreviouslyRequested =
                                                permissionPrefs.getBoolean("video_requested", false)
                                            videoPermissionBlockedBeforeRequest =
                                                android.os.Build.VERSION.SDK_INT >= 23 &&
                                                    videoPermissionPreviouslyRequested &&
                                                    !shouldShowRequestPermissionRationale(
                                                        android.Manifest.permission.READ_MEDIA_VIDEO,
                                                    )
                                            permissionPrefs.edit()
                                                .putBoolean("video_requested", true)
                                                .apply()
                                            launchMediaPermissionRequest()
                                        }
                                    },
                                    analysisSource = container.mediaAnalysisSource,
                                    onStartAnalysis = container.mediaAnalysisScheduler::activate,
                                    onStartAnalysisOver = {
                                        MediaAnalysisWorker.startOver(applicationContext)
                                    },
                                )
                            }
                        } else {
                            PermissionScreen(
                                onRequestPermission = { launchMediaPermissionRequest() },
                                onOpenSettings = { openAppSettings() },
                            )
                        }

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
    }

    private fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        startActivity(intent)
    }
}
