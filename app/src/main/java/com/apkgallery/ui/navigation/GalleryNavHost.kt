package com.apkgallery.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.apkgallery.data.FavouritesSource
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.data.MediaSource
import com.apkgallery.data.MediaAnalysisSource
import com.apkgallery.data.SettingsSource
import com.apkgallery.domain.MediaAccess
import com.apkgallery.ui.screens.AlbumScreen
import com.apkgallery.ui.screens.FavouritesScreen
import com.apkgallery.ui.screens.CleanupScreen
import com.apkgallery.ui.screens.HomeScreen
import com.apkgallery.ui.screens.IgnoredFoldersScreen
import com.apkgallery.ui.screens.SearchScreen

@Composable
fun GalleryNavHost(
    mediaSource: MediaSource,
    favouritesSource: FavouritesSource,
    ignoredFoldersSource: IgnoredFoldersSource,
    settingsSource: SettingsSource,
    mediaAccess: MediaAccess = MediaAccess.Full,
    onManageMediaAccess: () -> Unit = {},
    modifier: Modifier = Modifier,
    analysisSource: MediaAnalysisSource? = null,
    onStartAnalysis: () -> Unit = {},
    onStartAnalysisOver: suspend () -> Unit = {},
) {
    val navController: NavHostController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "home",
        modifier = modifier,
    ) {
        composable("home") {
            HomeScreen(
                mediaSource = mediaSource,
                favouritesSource = favouritesSource,
                ignoredFoldersSource = ignoredFoldersSource,
                onAlbumClick = { bucketId ->
                    navController.navigate("album/${Uri.encode(bucketId)}")
                },
                onFavouritesClick = {
                    navController.navigate("favourites")
                },
                onShowIgnoredFolders = {
                    navController.navigate("ignored_folders")
                },
                onSearchClick = {
                    navController.navigate("search")
                },
                onShowCleanup = if (analysisSource != null) {
                    { navController.navigate("cleanup") }
                } else null,
                mediaAccess = mediaAccess,
                onManageMediaAccess = onManageMediaAccess,
            )
        }

        composable("search") {
            SearchScreen(
                mediaSource = mediaSource,
                favouritesSource = favouritesSource,
                ignoredFoldersSource = ignoredFoldersSource,
                settingsSource = settingsSource,
                onBack = { navController.popBackStack() },
                onAlbumClick = { bucketId ->
                    navController.navigate("album/${Uri.encode(bucketId)}")
                },
            )
        }

        composable(
            route = "album/{bucketId}",
            arguments = listOf(navArgument("bucketId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val bucketId = Uri.decode(backStackEntry.arguments?.getString("bucketId") ?: "")
            AlbumScreen(
                bucketId = bucketId,
                mediaSource = mediaSource,
                favouritesSource = favouritesSource,
                settingsSource = settingsSource,
                onBack = { navController.popBackStack() },
            )
        }

        composable("favourites") {
            FavouritesScreen(
                mediaSource = mediaSource,
                favouritesSource = favouritesSource,
                settingsSource = settingsSource,
                ignoredFoldersSource = ignoredFoldersSource,
                onBack = { navController.popBackStack() },
            )
        }

        composable("ignored_folders") {
            IgnoredFoldersScreen(
                mediaSource = mediaSource,
                ignoredFoldersSource = ignoredFoldersSource,
                onBack = { navController.popBackStack() },
            )
        }

        if (analysisSource != null) {
            composable("cleanup") {
                CleanupScreen(
                    mediaSource = mediaSource,
                    favouritesSource = favouritesSource,
                    ignoredFoldersSource = ignoredFoldersSource,
                    analysisSource = analysisSource,
                    onBack = { navController.popBackStack() },
                    onStart = onStartAnalysis,
                    onStartOver = onStartAnalysisOver,
                    mediaAccess = mediaAccess,
                    onManageMediaAccess = onManageMediaAccess,
                )
            }
        }
    }
}
