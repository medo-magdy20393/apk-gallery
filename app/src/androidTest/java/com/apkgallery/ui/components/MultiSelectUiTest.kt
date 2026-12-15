package com.apkgallery.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import com.apkgallery.data.FavouritesSource
import com.apkgallery.data.MediaSource
import com.apkgallery.domain.Favourite
import com.apkgallery.domain.FavouriteKey
import com.apkgallery.domain.MediaItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Rule
import org.junit.Test

private class FakeFavouritesSource : FavouritesSource {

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

private class FakeMediaSource : MediaSource {

    private val _mediaItemsFlow = MutableStateFlow<List<MediaItem>>(emptyList())

    fun addItems(vararg items: MediaItem) {
        _mediaItemsFlow.value = _mediaItemsFlow.value + items
    }

    override suspend fun getMediaItems(): List<MediaItem> = _mediaItemsFlow.value

    override fun observeMediaItems(): Flow<List<MediaItem>> = _mediaItemsFlow.asStateFlow()
}

class MultiSelectUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun columnsMenuChangesActiveGridChoiceWithoutSettingsSource() {
        val favouritesSource = FakeFavouritesSource()
        val mediaSource = FakeMediaSource()
        val item = MediaItem(1L, "u1", "image/jpeg", 1000, "b", "A", "", false)

        composeTestRule.setContent {
            MediaGridContent(
                title = "Test", items = listOf(item), favouritesSource = favouritesSource,
                mediaSource = mediaSource, onBack = {},
            )
        }

        composeTestRule.onNodeWithText("Columns · 3").performClick()
        composeTestRule.onNodeWithText("4 columns").performClick()
        composeTestRule.onNodeWithText("Columns · 4").assertIsDisplayed()
    }

    @Test
    fun longPressTileEntersMultiSelectAndShowsBadge() {
        val favouritesSource = FakeFavouritesSource()
        val mediaSource = FakeMediaSource()
        val item = MediaItem(1L, "u1", "image/jpeg", 1000, "b", "A", "", false)

        composeTestRule.setContent {
            MediaGridContent(
                title = "Test",
                items = listOf(item),
                favouritesSource = favouritesSource,
                mediaSource = mediaSource,
                onBack = {},
            )
        }

        composeTestRule.onNodeWithTag("media_tile")
            .performTouchInput { longClick() }

        composeTestRule.onNodeWithText("1 selected").assertIsDisplayed()
    }

    @Test
    fun selectAllSelectsEveryTileAndUnselectAllClears() {
        val favouritesSource = FakeFavouritesSource()
        val mediaSource = FakeMediaSource()
        val itemA = MediaItem(1L, "u1", "image/jpeg", 1000, "b", "A", "", false)
        val itemB = MediaItem(2L, "u2", "image/jpeg", 1000, "b", "A", "", false)

        composeTestRule.setContent {
            MediaGridContent(
                title = "Test",
                items = listOf(itemA, itemB),
                favouritesSource = favouritesSource,
                mediaSource = mediaSource,
                onBack = {},
            )
        }

        composeTestRule.onAllNodesWithTag("media_tile")[0]
            .performTouchInput { longClick() }

        composeTestRule.onNodeWithContentDescription("Select all")
            .assertIsDisplayed()
            .performClick()

        composeTestRule.onNodeWithText("2 selected").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Unselect all")
            .assertIsDisplayed()
            .performClick()

        composeTestRule.onNodeWithText("0 selected").assertIsDisplayed()
    }

    @Test
    fun dragAfterLongPressExtendsSelection() {
        val favouritesSource = FakeFavouritesSource()
        val mediaSource = FakeMediaSource()
        val itemA = MediaItem(1L, "u1", "image/jpeg", 1000, "b", "A", "", false)
        val itemB = MediaItem(2L, "u2", "image/jpeg", 1000, "b", "A", "", false)

        composeTestRule.setContent {
            MediaGridContent(
                title = "Test",
                items = listOf(itemA, itemB),
                favouritesSource = favouritesSource,
                mediaSource = mediaSource,
                onBack = {},
            )
        }

        // Long-press the first tile, then drag right across the second tile
        // in small steps so each crossed tile registers a hit.
        composeTestRule.onAllNodesWithTag("media_tile")[0].performTouchInput {
            down(0, center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis)
            repeat(12) { step ->
                moveTo(0, center + Offset(80f * (step + 1), 0f))
            }
            up(0)
        }

        composeTestRule.onNodeWithText("2 selected").assertIsDisplayed()
    }
}
