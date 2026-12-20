package com.apkgallery.ui.screens

import android.os.Build
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.apkgallery.data.IgnoredFoldersSource
import com.apkgallery.data.MediaAnalysisSource
import com.apkgallery.domain.FavouriteKey
import com.apkgallery.domain.MediaAccess
import com.apkgallery.domain.MediaAnalysisRecord
import com.apkgallery.domain.MediaItem
import com.apkgallery.domain.toFavouriteKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * Cleanup screen coverage for the group quick actions and the visibility
 * rules (limited access, ignored folders). Suggestions come from fakes; the
 * Trash consent dialog itself is device-only and stays out of these tests.
 */
class CleanupUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val ignoredFoldersSource = FakeIgnoredFoldersSource()
    private val favouritesSource = FakeFavouritesSource()
    private val trashLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Move to Trash" else "Delete"

    private fun setContent(
        mediaSource: FakeMediaSource,
        analysisSource: MediaAnalysisSource,
        mediaAccess: MediaAccess = MediaAccess.Full,
        onManageMediaAccess: () -> Unit = {},
        ignoredFoldersSource: IgnoredFoldersSource = this.ignoredFoldersSource,
    ) {
        composeTestRule.setContent {
            CleanupScreen(
                mediaSource = mediaSource,
                favouritesSource = favouritesSource,
                ignoredFoldersSource = ignoredFoldersSource,
                analysisSource = analysisSource,
                onBack = {},
                onStart = {},
                onStartOver = {},
                mediaAccess = mediaAccess,
                onManageMediaAccess = onManageMediaAccess,
            )
        }
    }

    @Test
    fun selectOthersInDuplicateGroupSelectsEveryCopyButTheSuggestedKeeper() = runTest {
        val keeper = photo(id = 1L, name = "IMG_0001.jpg", addedAt = 1_000, sizeBytes = 1_000_000)
        val copy = photo(id = 2L, name = "IMG_0002.jpg", addedAt = 2_000, sizeBytes = 1_000_000)
        val mediaSource = FakeMediaSource().apply { addItems(keeper, copy) }
        // 11 dHash bits apart — beyond SIMILAR_THRESHOLD_BITS — so the pair
        // forms only a Duplicate group and each name renders once.
        val analysisSource = FakeAnalysisSource(
            listOf(
                record(keeper, contentHash = "same", perceptualHash = 0L),
                record(copy, contentHash = "same", perceptualHash = 0x7FFL),
            ),
        )
        favouritesSource.toggle(copy.toFavouriteKey())
        setContent(mediaSource, analysisSource)

        composeTestRule.onNodeWithText("Duplicates").assertIsDisplayed()

        composeTestRule.onNodeWithText("Select others").performClick()

        composeTestRule.onNodeWithText("1 selected").assertIsDisplayed()
        composeTestRule.onNodeWithText("IMG_0001.jpg").assertIsNotSelected()
        composeTestRule.onNodeWithText("IMG_0002.jpg").assertIsSelected()
        // The heart badge shows on the favourited copy inside the group.
        composeTestRule.onAllNodesWithContentDescription("Favourite").assertCountEquals(1)
    }

    @Test
    fun similarGroupStartsUnselectedAndSelectGroupSelectsTheWholeGroup() = runTest {
        val first = photo(id = 1L, name = "IMG_0001.jpg", addedAt = 1_000, sizeBytes = 3_000)
        val second = photo(id = 2L, name = "IMG_0002.jpg", addedAt = 5_000, sizeBytes = 4_000)
        val mediaSource = FakeMediaSource().apply { addItems(first, second) }
        val analysisSource = FakeAnalysisSource(
            listOf(
                record(first, perceptualHash = 0L),
                record(second, perceptualHash = 1L),
            ),
        )
        setContent(mediaSource, analysisSource)

        composeTestRule.onNodeWithText("Similar").assertIsDisplayed()
        // Nothing is ever pre-selected in Similar Groups.
        composeTestRule.onNodeWithText("IMG_0001.jpg").assertIsNotSelected()
        composeTestRule.onNodeWithText("IMG_0002.jpg").assertIsNotSelected()
        composeTestRule.onAllNodesWithText(trashLabel).assertCountEquals(0)

        composeTestRule.onNodeWithText("Select group").performClick()

        composeTestRule.onNodeWithText("2 selected").assertIsDisplayed()
        composeTestRule.onNodeWithText("IMG_0001.jpg").assertIsSelected()
        composeTestRule.onNodeWithText("IMG_0002.jpg").assertIsSelected()
        composeTestRule.onNodeWithText(trashLabel).assertIsDisplayed()

        // Tapping a selected row toggles it back out again.
        composeTestRule.onNodeWithText("IMG_0001.jpg").performClick()
        composeTestRule.onNodeWithText("1 selected").assertIsDisplayed()
    }

    @Test
    fun ignoredFoldersAreExcludedBeforeSuggestionsAndSelection() = runTest {
        val keeper = photo(id = 1L, name = "IMG_0001.jpg", addedAt = 1_000, sizeBytes = 1_000_000)
        val hiddenCopy = photo(
            id = 2L, name = "IMG_0002.jpg", addedAt = 2_000,
            sizeBytes = 1_000_000, bucketId = "bucket-hidden", album = "Hidden",
        )
        val mediaSource = FakeMediaSource().apply { addItems(keeper, hiddenCopy) }
        val analysisSource = FakeAnalysisSource(
            listOf(
                record(keeper, contentHash = "same", perceptualHash = 0L),
                record(hiddenCopy, contentHash = "same", perceptualHash = 1L shl 20),
            ),
        )
        ignoredFoldersSource.ignore("bucket-hidden")
        setContent(mediaSource, analysisSource)

        // Only the visible copy remains, so the pair is no longer a duplicate.
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("Nothing to clean up right now.")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onAllNodesWithText("Duplicates").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("IMG_0002.jpg").assertCountEquals(0)
    }

    @Test
    fun photosOnlyAccessShowsBannerAndStillSuggestsFromVisibleItems() = runTest {
        val shot = photo(
            id = 1L, name = "SHOT_0001.jpg", addedAt = 1_000, sizeBytes = 2_000_000,
            bucketId = "bucket-shots", album = "Screenshots", path = "Pictures/Screenshots/",
        )
        val mediaSource = FakeMediaSource().apply { addItems(shot) }
        var manageCount = 0
        setContent(
            mediaSource,
            FakeAnalysisSource(),
            mediaAccess = MediaAccess.PhotosOnly,
            onManageMediaAccess = { manageCount++ },
        )

        composeTestRule.onNodeWithText("Videos are hidden. Allow video access to see them.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Manage").performClick()
        assertEquals(1, manageCount)

        // Screenshots need no analysis, so the suggestion is already listed.
        composeTestRule.onNodeWithText("Screenshots").assertIsDisplayed()
        composeTestRule.onNodeWithText("SHOT_0001.jpg").assertIsDisplayed()
    }

    @Test
    fun photosOnlyAccessNeverSuggestsVideosFromAReplayedSnapshot() = runTest {
        // The snapshot still holds videos, as one cached under an earlier
        // Full grant replays before the next MediaStore query lands.
        val shot = photo(
            id = 1L, name = "SHOT_0001.jpg", addedAt = 1_000, sizeBytes = 2_000_000,
            bucketId = "bucket-shots", album = "Screenshots", path = "Pictures/Screenshots/",
        )
        val video = video(id = 2L, name = "VID_0001.mp4", addedAt = 500, sizeBytes = 150L * 1024 * 1024)
        val mediaSource = FakeMediaSource().apply { addItems(shot, video) }
        setContent(mediaSource, FakeAnalysisSource(), mediaAccess = MediaAccess.PhotosOnly)

        // Videos stay hidden: no row and no Large videos card from the replay.
        composeTestRule.onAllNodesWithText("VID_0001.mp4").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Large videos").assertCountEquals(0)
        // Photos keep their suggestions.
        composeTestRule.onNodeWithText("Screenshots").assertIsDisplayed()
        composeTestRule.onNodeWithText("SHOT_0001.jpg").assertIsDisplayed()
    }

    @Test
    fun suggestionsWaitForTheIgnoreListBeforeRendering() = runTest {
        val keeper = photo(id = 1L, name = "IMG_0001.jpg", addedAt = 1_000, sizeBytes = 1_000_000)
        val hiddenCopy = photo(
            id = 2L, name = "IMG_0002.jpg", addedAt = 2_000,
            sizeBytes = 1_000_000, bucketId = "bucket-hidden", album = "Hidden",
        )
        val mediaSource = FakeMediaSource().apply { addItems(keeper, hiddenCopy) }
        val lateIgnoredFolders = LateIgnoredFoldersSource()
        setContent(
            mediaSource,
            FakeAnalysisSource(
                listOf(
                    record(keeper, contentHash = "same", perceptualHash = 0L),
                    record(hiddenCopy, contentHash = "same", perceptualHash = 1L shl 20),
                ),
            ),
            ignoredFoldersSource = lateIgnoredFolders,
        )
        composeTestRule.waitForIdle()

        // The Ignore List has not emitted yet, so nothing is rendered — the
        // ignored copy never flashes as a duplicate before the list arrives.
        composeTestRule.onAllNodesWithText("IMG_0001.jpg").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("IMG_0002.jpg").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Nothing to clean up right now.").assertCountEquals(0)

        lateIgnoredFolders.emit(setOf("bucket-hidden"))
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("Nothing to clean up right now.")
                .fetchSemanticsNodes().isNotEmpty()
        }
        // With the copy hidden, the lone keeper is no longer a duplicate.
        composeTestRule.onAllNodesWithText("IMG_0002.jpg").assertCountEquals(0)
    }

    @Test
    fun selectOthersDeselectsTheKeeperWhenItWasSelectedFirst() = runTest {
        val keeper = photo(id = 1L, name = "IMG_0001.jpg", addedAt = 1_000, sizeBytes = 1_000_000)
        val copy = photo(id = 2L, name = "IMG_0002.jpg", addedAt = 2_000, sizeBytes = 1_000_000)
        val mediaSource = FakeMediaSource().apply { addItems(keeper, copy) }
        // 11 dHash bits apart — beyond SIMILAR_THRESHOLD_BITS — so the pair
        // forms only a Duplicate group and each name renders once.
        val analysisSource = FakeAnalysisSource(
            listOf(
                record(keeper, contentHash = "same", perceptualHash = 0L),
                record(copy, contentHash = "same", perceptualHash = 0x7FFL),
            ),
        )
        setContent(mediaSource, analysisSource)

        composeTestRule.onNodeWithText("Duplicates").assertIsDisplayed()
        // The keeper is picked manually first.
        composeTestRule.onNodeWithText("IMG_0001.jpg").performClick()
        composeTestRule.onNodeWithText("1 selected").assertIsDisplayed()

        composeTestRule.onNodeWithText("Select others").performClick()

        // The selection still ends on the copies only: the keeper is deselected.
        composeTestRule.onNodeWithText("1 selected").assertIsDisplayed()
        composeTestRule.onNodeWithText("IMG_0001.jpg").assertIsNotSelected()
        composeTestRule.onNodeWithText("IMG_0002.jpg").assertIsSelected()
    }

    @Test
    fun selectOthersDropsTheKeeperPickedThroughAnotherCategoryAndKeepsOutsideSelections() = runTest {
        // IMG_0001 is both the duplicate keeper and part of the similar run
        // with IMG_0003; IMG_0002 is its only copy.
        val keeper = photo(id = 1L, name = "IMG_0001.jpg", addedAt = 1_000, sizeBytes = 1_000_000)
        val outside = photo(id = 2L, name = "IMG_0003.jpg", addedAt = 1_100, sizeBytes = 3_000)
        val copy = photo(id = 3L, name = "IMG_0002.jpg", addedAt = 60_000, sizeBytes = 1_000_000)
        val mediaSource = FakeMediaSource().apply { addItems(keeper, outside, copy) }
        val analysisSource = FakeAnalysisSource(
            listOf(
                record(keeper, contentHash = "same", perceptualHash = 0L),
                record(outside, contentHash = "outside", perceptualHash = 1L),
                record(copy, contentHash = "same", perceptualHash = 1L shl 20),
            ),
        )
        setContent(mediaSource, analysisSource)

        composeTestRule.onNodeWithText("Similar").assertIsDisplayed()
        // The keeper joins the selection through the Similar group's action.
        composeTestRule.onNodeWithText("Select group").performClick()
        composeTestRule.onNodeWithText("2 selected").assertIsDisplayed()

        composeTestRule.onNodeWithText("Select others").performClick()

        // The keeper leaves the selection, the copy is in, and the selection
        // outside the group (the similar co-member) is preserved.
        composeTestRule.onNodeWithText("2 selected").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("IMG_0001.jpg")[0].assertIsNotSelected()
        composeTestRule.onAllNodesWithText("IMG_0002.jpg")[0].assertIsSelected()
        composeTestRule.onAllNodesWithText("IMG_0003.jpg")[0].assertIsSelected()
    }

    @Test
    fun selectionFollowsVisibilityAndNeverReappearsWhenTheItemReturns() = runTest {
        val shot = photo(
            id = 1L, name = "SHOT_0001.jpg", addedAt = 1_000, sizeBytes = 2_000_000,
            bucketId = "bucket-shots", album = "Screenshots", path = "Pictures/Screenshots/",
        )
        val mediaSource = FakeMediaSource().apply { addItems(shot) }
        setContent(mediaSource, FakeAnalysisSource(listOf(record(shot, perceptualHash = 0L))))

        composeTestRule.onNodeWithText("SHOT_0001.jpg").performClick()
        composeTestRule.onNodeWithText("1 selected").assertIsDisplayed()

        // The folder is ignored while the shot stays selected, so the count
        // drops with the row and Trash has nothing left to trash.
        ignoredFoldersSource.ignore("bucket-shots")
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("0 selected").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("0 selected").assertIsDisplayed()
        composeTestRule.onNodeWithText(trashLabel).assertIsNotEnabled()
        composeTestRule.onAllNodesWithText("SHOT_0001.jpg").assertCountEquals(0)

        // Un-ignoring brings the row back — without the stale selection.
        ignoredFoldersSource.unignore("bucket-shots")
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("SHOT_0001.jpg").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("SHOT_0001.jpg").assertIsNotSelected()
        composeTestRule.onNodeWithText("0 selected").assertIsDisplayed()
    }

    private fun photo(
        id: Long,
        name: String,
        addedAt: Long,
        sizeBytes: Long,
        bucketId: String = "bucket-a",
        album: String = "Camera",
        path: String = "DCIM/Camera/",
    ) = MediaItem(
        id = id,
        uri = "content://media/$id",
        mimeType = "image/jpeg",
        dateAdded = addedAt,
        bucketId = bucketId,
        bucketDisplayName = album,
        relativePath = path,
        isVideo = false,
        name = name,
        sizeBytes = sizeBytes,
        dateModified = 10L,
    )

    private fun video(
        id: Long,
        name: String,
        addedAt: Long,
        sizeBytes: Long,
        bucketId: String = "bucket-videos",
        album: String = "Movies",
        path: String = "DCIM/Camera/",
    ) = MediaItem(
        id = id,
        uri = "content://media/$id",
        mimeType = "video/mp4",
        dateAdded = addedAt,
        bucketId = bucketId,
        bucketDisplayName = album,
        relativePath = path,
        isVideo = true,
        name = name,
        sizeBytes = sizeBytes,
        dateModified = 10L,
    )

    /** A record that is fresh and complete for [forItem] unless overridden. */
    private fun record(
        forItem: MediaItem,
        contentHash: String? = null,
        perceptualHash: Long? = if (forItem.isVideo) null else 0L,
    ) = MediaAnalysisRecord(
        key = forItem.toFavouriteKey(),
        sizeBytes = forItem.sizeBytes,
        dateModified = forItem.dateModified,
        contentHash = contentHash,
        perceptualHash = perceptualHash,
        topics = null,
    )

    private class FakeAnalysisSource(
        initial: List<MediaAnalysisRecord> = emptyList(),
    ) : MediaAnalysisSource {

        private val _records = MutableStateFlow(initial)

        override fun observe(): Flow<List<MediaAnalysisRecord>> = _records.asStateFlow()

        override suspend fun read(): List<MediaAnalysisRecord> = _records.value

        override suspend fun upsert(record: MediaAnalysisRecord) {
            _records.value = _records.value + record
        }

        override suspend fun retainOnly(keys: Set<FavouriteKey>) {
            _records.value = _records.value.filter { it.key in keys }
        }

        override suspend fun clear() {
            _records.value = emptyList()
        }
    }
}

/** An Ignore List that has not emitted yet — like the stored one before its first read. */
private class LateIgnoredFoldersSource : IgnoredFoldersSource {

    private val buckets = MutableStateFlow<Set<String>?>(null)

    fun emit(bucketIds: Set<String>) {
        buckets.value = bucketIds
    }

    override fun observeIgnoredBucketIds(): Flow<Set<String>> = buckets.filterNotNull()

    override suspend fun ignore(bucketId: String) {
        buckets.value = (buckets.value ?: emptySet()) + bucketId
    }

    override suspend fun unignore(bucketId: String) {
        buckets.value = (buckets.value ?: emptySet()) - bucketId
    }
}
