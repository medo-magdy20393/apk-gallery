package com.apkgallery.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.apkgallery.data.MediaSource
import com.apkgallery.domain.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Composable
    private fun homeScreen(
        mediaSource: MediaSource,
        onShowIgnoredFolders: () -> Unit = {},
        onSearchClick: () -> Unit = {},
    ) {
        HomeScreen(
            mediaSource = mediaSource,
            favouritesSource = FakeFavouritesSource(),
            ignoredFoldersSource = FakeIgnoredFoldersSource(),
            onAlbumClick = {},
            onFavouritesClick = {},
            onShowIgnoredFolders = onShowIgnoredFolders,
            onSearchClick = onSearchClick,
        )
    }

    @Test
    fun topBarShowsTitleSearchAndMoreMenu() {
        val mediaSource = FakeMediaSource()
        mediaSource.addItems(MediaItem(1L, "u1", "image/jpeg", 1000, "bucket_a", "Album A", "", false))

        composeTestRule.setContent { homeScreen(mediaSource) }

        composeTestRule.onNodeWithText("Gallery").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Search").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("More options").assertIsDisplayed()
    }

    @Test
    fun moreMenuOpensIgnoredFoldersAndReplacesTheTile() {
        val mediaSource = FakeMediaSource()
        mediaSource.addItems(MediaItem(1L, "u1", "image/jpeg", 1000, "bucket_a", "Album A", "", false))
        var opened = 0

        composeTestRule.setContent { homeScreen(mediaSource, onShowIgnoredFolders = { opened++ }) }

        // The old unlabeled overflow tile is gone: Ignored folders only exists
        // inside the More menu.
        composeTestRule.onAllNodesWithContentDescription("Ignored folders").assertCountEquals(0)

        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("Ignored folders").assertIsDisplayed().performClick()

        assertEquals(1, opened)
    }

    @Test
    fun searchActionInvokesTheSearchHook() {
        val mediaSource = FakeMediaSource()
        mediaSource.addItems(MediaItem(1L, "u1", "image/jpeg", 1000, "bucket_a", "Album A", "", false))
        var searches = 0

        composeTestRule.setContent { homeScreen(mediaSource, onSearchClick = { searches++ }) }

        composeTestRule.onNodeWithContentDescription("Search").performClick()

        assertEquals(1, searches)
    }

    @Test
    fun favouritesCardStaysPinnedFirst() {
        val mediaSource = FakeMediaSource()
        mediaSource.addItems(
            MediaItem(3L, "u3", "image/jpeg", 3000, "bucket_a", "Album A", "", false),
            MediaItem(2L, "u2", "image/jpeg", 2000, "bucket_b", "Album B", "", false),
            MediaItem(1L, "u1", "image/jpeg", 1000, "bucket_c", "Album C", "", false),
        )

        composeTestRule.setContent { homeScreen(mediaSource) }

        val favouritesTop = composeTestRule.onNodeWithText("Favourites")
            .getUnclippedBoundsInRoot().top
        val lastAlbumTop = composeTestRule.onNodeWithText("Album C")
            .getUnclippedBoundsInRoot().top

        assertTrue("Favourites must stay above every album", favouritesTop < lastAlbumTop)
    }
}
