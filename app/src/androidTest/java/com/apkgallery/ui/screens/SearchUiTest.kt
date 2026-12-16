package com.apkgallery.ui.screens

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.domain.MediaItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Ignore List that stays silent until the test emits, like a slow Room query. */
private class DeferredIgnoredFoldersSource : IgnoredFoldersSource {

    private val _ignored = MutableSharedFlow<Set<String>>(extraBufferCapacity = 1)

    override fun observeIgnoredBucketIds(): Flow<Set<String>> = _ignored

    override suspend fun ignore(bucketId: String) {
        _ignored.emit(setOf(bucketId))
    }

    override suspend fun unignore(bucketId: String) {
        _ignored.emit(emptySet())
    }
}

class SearchUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun mediaItem(
        id: Long,
        name: String,
        bucketId: String,
        albumName: String,
        dateAdded: Long = 1_700_000_000_000L,
    ) = MediaItem(
        id = id,
        uri = "content://media/$id",
        mimeType = "image/jpeg",
        dateAdded = dateAdded,
        bucketId = bucketId,
        bucketDisplayName = albumName,
        relativePath = "",
        isVideo = false,
        name = name,
    )

    @Test
    fun emptyQueryShowsExamples() {
        composeTestRule.setContent {
            SearchScreen(
                mediaSource = FakeMediaSource(),
                favouritesSource = FakeFavouritesSource(),
                ignoredFoldersSource = FakeIgnoredFoldersSource(),
                onBack = {},
                onAlbumClick = {},
            )
        }

        composeTestRule.onNodeWithText("Search your gallery").assertIsDisplayed()
        composeTestRule.onNodeWithText("Try:").assertIsDisplayed()
        composeTestRule.onNodeWithText("A year — 2024").assertIsDisplayed()
        composeTestRule.onNodeWithText("A month — March 2024").assertIsDisplayed()
    }

    @Test
    fun fileQueryShowsResultsAndHidesIgnoredFolders() {
        val mediaSource = FakeMediaSource()
        mediaSource.addItems(
            mediaItem(1L, "beach_day.jpg", "visible", "Holiday"),
            mediaItem(2L, "beach_night.jpg", "hidden", "Ignored folder"),
        )
        val ignoredFolders = FakeIgnoredFoldersSource()
        runBlocking { ignoredFolders.ignore("hidden") }

        composeTestRule.setContent {
            SearchScreen(
                mediaSource = mediaSource,
                favouritesSource = FakeFavouritesSource(),
                ignoredFoldersSource = ignoredFolders,
                onBack = {},
                onAlbumClick = {},
            )
        }

        composeTestRule.onNodeWithTag("search_field").performTextInput("beach")

        composeTestRule.onAllNodesWithTag("media_tile").assertCountEquals(1)
        composeTestRule.onNodeWithText("Results for “beach”").assertIsDisplayed()
    }

    @Test
    fun noMatchShowsTheQueryAndExamples() {
        val mediaSource = FakeMediaSource()
        mediaSource.addItems(mediaItem(1L, "beach_day.jpg", "visible", "Holiday"))

        composeTestRule.setContent {
            SearchScreen(
                mediaSource = mediaSource,
                favouritesSource = FakeFavouritesSource(),
                ignoredFoldersSource = FakeIgnoredFoldersSource(),
                onBack = {},
                onAlbumClick = {},
            )
        }

        composeTestRule.onNodeWithTag("search_field").performTextInput("zzzz")

        composeTestRule.onNodeWithText("No results for “zzzz”").assertIsDisplayed()
        composeTestRule.onNodeWithText("A day — 16 December 2026 or 16/12/2026").assertIsDisplayed()
    }

    @Test
    fun albumChipOpensTheAlbum() {
        val mediaSource = FakeMediaSource()
        mediaSource.addItems(
            mediaItem(1L, "IMG_0001.jpg", "holiday_bucket", "Holiday Photos"),
        )
        var openedBucket: String? = null

        composeTestRule.setContent {
            SearchScreen(
                mediaSource = mediaSource,
                favouritesSource = FakeFavouritesSource(),
                ignoredFoldersSource = FakeIgnoredFoldersSource(),
                onBack = {},
                onAlbumClick = { openedBucket = it },
            )
        }

        composeTestRule.onNodeWithTag("search_field").performTextInput("holiday")
        composeTestRule.onNodeWithText("Holiday Photos").assertIsDisplayed().performClick()

        assertEquals("holiday_bucket", openedBucket)
    }

    @Test
    fun resultsSupportMultiSelectAndTheViewerLikeAnAlbum() {
        val mediaSource = FakeMediaSource()
        mediaSource.addItems(
            mediaItem(1L, "beach_day.jpg", "visible", "Holiday"),
            mediaItem(2L, "beach_night.jpg", "visible", "Holiday"),
        )

        composeTestRule.setContent {
            SearchScreen(
                mediaSource = mediaSource,
                favouritesSource = FakeFavouritesSource(),
                ignoredFoldersSource = FakeIgnoredFoldersSource(),
                onBack = {},
                onAlbumClick = {},
            )
        }

        composeTestRule.onNodeWithTag("search_field").performTextInput("beach")
        composeTestRule.onAllNodesWithTag("media_tile").assertCountEquals(2)

        // Long press enters multi-select and the embedded grid keeps its bar.
        composeTestRule.onAllNodesWithTag("media_tile")[0].performTouchInput { longClick() }
        composeTestRule.onNodeWithText("1 selected").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Select all").assertIsDisplayed()

        // Browsing controls cannot change the query or navigate away while
        // multi-select is active.
        composeTestRule.onAllNodesWithTag("search_field").assertCountEquals(0)

        // Leaving selection returns to the results with the query intact.
        composeTestRule.onNodeWithContentDescription("Cancel selection").performClick()
        composeTestRule.onNodeWithTag("search_field").assertTextContains("beach")

        // Tapping a tile opens the viewer with its actions, and the viewer owns
        // the whole screen instead of leaving search controls above it.
        composeTestRule.onAllNodesWithTag("media_tile")[0].performClick()
        composeTestRule.onNodeWithContentDescription("Add to Favourites").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("search_field").assertCountEquals(0)
    }

    @Test
    fun resultsWaitForTheIgnoreListBeforeShowingAnything() {
        val mediaSource = FakeMediaSource()
        mediaSource.addItems(
            mediaItem(1L, "beach_day.jpg", "visible", "Holiday"),
            mediaItem(2L, "beach_night.jpg", "hidden", "Ignored folder"),
        )
        val ignoredFolders = DeferredIgnoredFoldersSource()
        val restorationTester = StateRestorationTester(composeTestRule)

        restorationTester.setContent {
            SearchScreen(
                mediaSource = mediaSource,
                favouritesSource = FakeFavouritesSource(),
                ignoredFoldersSource = ignoredFolders,
                onBack = {},
                onAlbumClick = {},
            )
        }

        // The media snapshot is already replayed, but the Ignore List has not
        // emitted: nothing may be shown, because it could include ignored Media
        // Items.
        composeTestRule.onNodeWithTag("search_field").performTextInput("beach")
        composeTestRule.onNodeWithTag("search_loading").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("media_tile").assertCountEquals(0)

        runBlocking { ignoredFolders.ignore("hidden") }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag("media_tile").assertCountEquals(1)

        // A restored query replays before the Ignore List emits again, and must
        // wait for it just the same.
        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.onNodeWithTag("search_loading").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("media_tile").assertCountEquals(0)

        runBlocking { ignoredFolders.ignore("hidden") }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("search_field").assertTextContains("beach")
        composeTestRule.onAllNodesWithTag("media_tile").assertCountEquals(1)
    }

    @Test
    fun querySurvivesInstanceStateRestoration() {
        val mediaSource = FakeMediaSource()
        mediaSource.addItems(mediaItem(1L, "beach_day.jpg", "visible", "Holiday"))
        val restorationTester = StateRestorationTester(composeTestRule)

        restorationTester.setContent {
            SearchScreen(
                mediaSource = mediaSource,
                favouritesSource = FakeFavouritesSource(),
                ignoredFoldersSource = FakeIgnoredFoldersSource(),
                onBack = {},
                onAlbumClick = {},
            )
        }

        composeTestRule.onNodeWithTag("search_field").performTextInput("beach")
        composeTestRule.onAllNodesWithTag("media_tile").assertCountEquals(1)

        restorationTester.emulateSavedInstanceStateRestore()

        composeTestRule.onNodeWithText("beach").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("media_tile").assertCountEquals(1)
    }
}
