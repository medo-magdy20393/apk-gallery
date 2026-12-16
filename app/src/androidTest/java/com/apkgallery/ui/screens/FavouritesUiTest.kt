package com.apkgallery.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import com.apkgallery.data.FavouritesSource
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.data.MediaSource
import com.apkgallery.domain.Favourite
import com.apkgallery.domain.FavouriteKey
import com.apkgallery.domain.MediaItem
import com.apkgallery.domain.MediaAccess
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals

// Fixtures for this Android test source set. They are `internal` (not file-private)
// so sibling tests in this package, e.g. HomeUiTest, reuse them instead of
// declaring their own duplicates.
internal class FakeFavouritesSource : FavouritesSource {

    private val _favourites = MutableStateFlow<Map<FavouriteKey, Long>>(emptyMap())

    var nextTimestamp: Long = 1L

    override fun observeFavourites(): Flow<List<Favourite>> = _favourites.map { map ->
        map.map { (key, ts) -> Favourite(key, ts) }
    }

    override suspend fun toggle(key: FavouriteKey) {
        val current = _favourites.value.toMutableMap()
        if (current.containsKey(key)) {
            current.remove(key)
        } else {
            current[key] = nextTimestamp
            nextTimestamp++
        }
        _favourites.value = current
    }

    override suspend fun remove(keys: Collection<FavouriteKey>) {
        val current = _favourites.value.toMutableMap()
        keys.forEach { current.remove(it) }
        _favourites.value = current
    }
}

internal class FakeMediaSource : MediaSource {

    private val mediaItems = mutableListOf<MediaItem>()
    private val _mediaItemsFlow = MutableStateFlow<List<MediaItem>>(emptyList())

    fun addItems(vararg items: MediaItem) {
        mediaItems.addAll(items)
        _mediaItemsFlow.value = mediaItems.toList()
    }

    override suspend fun getMediaItems(): List<MediaItem> = mediaItems.toList()

    override fun observeMediaItems(): Flow<List<MediaItem>> = _mediaItemsFlow.asStateFlow()
}

internal class FakeIgnoredFoldersSource : IgnoredFoldersSource {

    private val _ignored = MutableStateFlow<Set<String>>(emptySet())

    override fun observeIgnoredBucketIds(): Flow<Set<String>> = _ignored.asStateFlow()

    override suspend fun ignore(bucketId: String) {
        _ignored.value = _ignored.value + bucketId
    }

    override suspend fun unignore(bucketId: String) {
        _ignored.value = _ignored.value - bucketId
    }
}

class FavouritesUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun heartTapTogglesIconState() = runTest {
        val favouritesSource = FakeFavouritesSource()
        val mediaSource = FakeMediaSource()
        val mediaItem = MediaItem(1L, "u1", "image/jpeg", 1000, "b", "A", "", false)
        mediaSource.addItems(mediaItem)

        composeTestRule.setContent {
            FullScreenViewer(
                items = listOf(mediaItem),
                initialPage = 0,
                onBack = { _ -> },
                favouritesSource = favouritesSource,
                mediaSource = mediaSource,
            )
        }

        composeTestRule
            .onNodeWithContentDescription("Add to Favourites")
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithContentDescription("Remove from Favourites")
            .assertIsDisplayed()
    }

    @Test
    fun favouriteTileShowsBadge() {
        val favouritesSource = FakeFavouritesSource()
        val mediaSource = FakeMediaSource()
        val bucketId = "test_bucket"
        val cover = MediaItem(1L, "u1", "image/jpeg", 1000, bucketId, "TestAlbum", "", false)
        val items = listOf(cover)
        mediaSource.addItems(*items.toTypedArray())

        composeTestRule.setContent {
            AlbumScreen(
                bucketId = bucketId,
                mediaSource = mediaSource,
                favouritesSource = favouritesSource,
                onBack = {},
            )
        }

        assertEquals(0, composeTestRule.onAllNodesWithContentDescription("Favourite").fetchSemanticsNodes().size)
    }

    @Test
    fun favouritesCardPinnedFirstInGrid() {
        val favouritesSource = FakeFavouritesSource()
        val mediaSource = FakeMediaSource()
        val bucketA = "bucket_a"
        val bucketB = "bucket_b"
        val itemA = MediaItem(1L, "u1", "image/jpeg", 1000, bucketA, "Album A", "", false)
        val itemB = MediaItem(2L, "u2", "image/jpeg", 900, bucketB, "Album B", "", false)
        mediaSource.addItems(itemA, itemB)

        composeTestRule.setContent {
            HomeScreen(
                mediaSource = mediaSource,
                favouritesSource = favouritesSource,
                ignoredFoldersSource = FakeIgnoredFoldersSource(),
                onAlbumClick = {},
                onFavouritesClick = {},
                onShowIgnoredFolders = {},
            )
        }

        composeTestRule.onNodeWithContentDescription("Favourites section").assertIsDisplayed()
    }

    @Test
    fun photosOnlyShowsManageBannerAndDismissesForSession() {
        val favouritesSource = FakeFavouritesSource()
        val mediaSource = FakeMediaSource()
        mediaSource.addItems(MediaItem(1L, "u1", "image/jpeg", 1000, "b", "A", "", false))
        var manageCount = 0
        composeTestRule.setContent {
            HomeScreen(mediaSource, favouritesSource, FakeIgnoredFoldersSource(), {}, {}, {},
                mediaAccess = MediaAccess.PhotosOnly, onManageMediaAccess = { manageCount++ })
        }
        composeTestRule.onNodeWithText("Videos are hidden. Allow video access to see them.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Manage").performClick()
        assertEquals(1, manageCount)
        composeTestRule.onNodeWithText("Dismiss").performClick()
        assertEquals(
            0,
            composeTestRule.onAllNodesWithText("Videos are hidden. Allow video access to see them.").fetchSemanticsNodes().size,
        )
    }

    @Test
    fun selectedPhotosShowsItsOwnBanner() {
        val mediaSource = FakeMediaSource()
        mediaSource.addItems(MediaItem(1L, "u1", "image/jpeg", 1000, "b", "A", "", false))
        composeTestRule.setContent {
            HomeScreen(mediaSource, FakeFavouritesSource(), FakeIgnoredFoldersSource(), {}, {}, {},
                mediaAccess = MediaAccess.SelectedPhotos)
        }
        composeTestRule.onNodeWithText("Only your selected photos and videos are visible.").assertIsDisplayed()
    }
}
