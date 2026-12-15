package com.apkgallery.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.apkgallery.domain.MediaDetails
import org.junit.Rule
import org.junit.Test

/** The sheet body is read-only and shows a row only for a fact we actually have. */
class InfoSheetUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun setContent(details: MediaDetails?) {
        composeTestRule.setContent {
            MaterialTheme {
                InfoSheetContent(details = details)
            }
        }
    }

    @Test
    fun coreFactsAreShownAndMissingOptionalFactsHaveNoRows() {
        setContent(
            MediaDetails(
                name = "photo.jpg",
                album = "Camera",
                path = "/DCIM/Camera/photo.jpg",
                sizeBytes = 1024L,
                width = 4000,
                height = 3000,
                dateAdded = 1000L,
            ),
        )

        composeTestRule.onNodeWithText("Info").assertIsDisplayed()
        composeTestRule.onNodeWithText("Name").assertIsDisplayed()
        composeTestRule.onNodeWithText("photo.jpg").assertIsDisplayed()
        composeTestRule.onNodeWithText("Album").assertIsDisplayed()
        composeTestRule.onNodeWithText("Camera").assertIsDisplayed()
        composeTestRule.onNodeWithText("Location").assertIsDisplayed()
        composeTestRule.onNodeWithText("/DCIM/Camera/photo.jpg").assertIsDisplayed()
        composeTestRule.onNodeWithText("Size").assertIsDisplayed()
        composeTestRule.onNodeWithText("1.0 KB").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dimensions").assertIsDisplayed()
        composeTestRule.onNodeWithText("4000 × 3000").assertIsDisplayed()
        composeTestRule.onNodeWithText("Date added").assertIsDisplayed()

        composeTestRule.onNodeWithText("Date taken").assertDoesNotExist()
        composeTestRule.onNodeWithText("Coordinates").assertDoesNotExist()
        composeTestRule.onNodeWithText("Duration").assertDoesNotExist()
    }

    @Test
    fun presentOptionalFactsAreShown() {
        setContent(
            MediaDetails(
                dateTaken = 1_000L,
                camera = "Pixel 8",
                latitude = 37.7749,
                longitude = -122.4194,
                durationMs = 65_200L,
            ),
        )

        composeTestRule.onNodeWithText("Date taken").assertIsDisplayed()
        composeTestRule.onNodeWithText("Camera").assertIsDisplayed()
        composeTestRule.onNodeWithText("Pixel 8").assertIsDisplayed()
        composeTestRule.onNodeWithText("Coordinates").assertIsDisplayed()
        composeTestRule.onNodeWithText("37.77490, -122.41940").assertIsDisplayed()
        composeTestRule.onNodeWithText("Duration").assertIsDisplayed()
        composeTestRule.onNodeWithText("1:05").assertIsDisplayed()
    }

    @Test
    fun everyRowIsReachableWhenContentExceedsTheViewport() {
        // A short viewport stands in for a small screen, landscape or a large
        // font: the last rows must still be scrollable into view.
        composeTestRule.setContent {
            MaterialTheme {
                Box(Modifier.height(180.dp)) {
                    InfoSheetContent(
                        details = MediaDetails(
                            name = "IMG_0001.JPG",
                            album = "Camera",
                            path = "/storage/emulated/0/DCIM/Camera/IMG_0001.JPG",
                            sizeBytes = 12_345_678L,
                            width = 4032,
                            height = 3024,
                            dateAdded = 1_000L,
                            dateTaken = 2_000L,
                            camera = "Pixel 8",
                            latitude = 37.7749,
                            longitude = -122.4194,
                            durationMs = 65_200L,
                        ),
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Duration").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("1:05").assertIsDisplayed()
        composeTestRule.onNodeWithText("Name").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun whileLoadingItSaysSoInsteadOfShowingStaleFacts() {
        setContent(null)

        composeTestRule.onNodeWithText("Loading details…").assertIsDisplayed()
        composeTestRule.onNodeWithText("Name").assertDoesNotExist()
    }
}
