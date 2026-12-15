package com.apkgallery.ui.screens

import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Regression coverage for Ticket 11's stable viewer top bar and More menu. */
class ViewerChromeUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun setChrome(
        onEdit: () -> Unit = {},
        onMove: () -> Unit = {},
        onInfo: () -> Unit = {},
        onSlideshow: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            ViewerChrome(
                visible = true,
                currentPage = 1,
                pageCount = 4,
                isFavourite = false,
                onBack = {},
                onEdit = onEdit,
                onMove = onMove,
                onCopy = {},
                onSetAs = {},
                canCopy = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
                canSetAs = true,
                onInfo = onInfo,
                onShare = {},
                onDelete = {},
                onToggleFavourite = {},
                onSlideshow = onSlideshow,
            )
        }
    }

    @Test
    fun topBarShowsOnlyBackCounterHeartShareDeleteAndMore() {
        setChrome()

        composeTestRule.onNodeWithContentDescription("Back").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 / 4").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Add to Favourites").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Share").assertIsDisplayed()
        val deleteLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Move to Trash" else "Delete"
        composeTestRule.onNodeWithContentDescription(deleteLabel).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("More").assertIsDisplayed()

        // Edit and Move to album live in the menu, not as bare toolbar icons.
        assertEquals(0, composeTestRule.onAllNodesWithContentDescription("Edit").fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithContentDescription("Move").fetchSemanticsNodes().size)
    }

    @Test
    fun moreMenuEnablesTicket13ActionsWhenSupported() {
        setChrome()

        composeTestRule.onNodeWithContentDescription("More").performClick()

        composeTestRule.onNodeWithText("Edit").assertIsDisplayed().assertIsEnabled()
        composeTestRule.onNodeWithText("Move to album").assertIsDisplayed().assertIsEnabled()
        val copy = composeTestRule.onNodeWithText("Copy to album").assertIsDisplayed()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) copy.assertIsEnabled() else copy.assertIsNotEnabled()
        composeTestRule.onNodeWithText("Set as").assertIsDisplayed().assertIsEnabled()
        composeTestRule.onNodeWithText("Slideshow").assertIsDisplayed().assertIsEnabled()
        // Ticket 12: Info is a real action now, not a placeholder.
        composeTestRule.onNodeWithText("Info").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun workingMenuActionsInvokeCallbacksAndCloseTheMenu() {
        var edits = 0
        var moves = 0
        var infos = 0
        setChrome(onEdit = { edits++ }, onMove = { moves++ }, onInfo = { infos++ })

        composeTestRule.onNodeWithContentDescription("More").performClick()
        composeTestRule.onNodeWithText("Edit").performClick()
        assertEquals(1, edits)
        assertMenuClosed()

        composeTestRule.onNodeWithContentDescription("More").performClick()
        composeTestRule.onNodeWithText("Move to album").performClick()
        assertEquals(1, moves)
        assertMenuClosed()

        composeTestRule.onNodeWithContentDescription("More").performClick()
        composeTestRule.onNodeWithText("Info").performClick()
        assertEquals(1, infos)
        assertMenuClosed()
    }

    @Test
    fun slideshowMenuActionInvokesCallbackAndClosesMenu() {
        var starts = 0
        setChrome(onSlideshow = { starts++ })
        composeTestRule.onNodeWithContentDescription("More").performClick()
        composeTestRule.onNodeWithText("Slideshow").performClick()
        assertEquals(1, starts)
        assertMenuClosed()
    }

    private fun assertMenuClosed() {
        composeTestRule.waitUntil(timeoutMillis = 2_000L) {
            composeTestRule.onAllNodesWithText("Copy to album").fetchSemanticsNodes().isEmpty()
        }
    }
}
