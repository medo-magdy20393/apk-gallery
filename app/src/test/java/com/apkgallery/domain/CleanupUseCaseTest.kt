package com.apkgallery.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanupUseCaseTest {

    // --- Duplicate Groups ---

    @Test fun duplicateGroupSuggestsKeepingTheEarliestAddedCopy() {
        val early = item(id = 1, addedAt = 100)
        val late = item(id = 2, addedAt = 200)
        val suggestions = CleanupUseCase.suggest(
            listOf(late, early),
            listOf(record(early, contentHash = "same"), record(late, contentHash = "same")),
        )
        val group = suggestions.duplicateGroups.single()
        assertEquals(early, group.keeper)
        assertEquals(listOf(early, late), group.items)
        assertEquals(early.sizeBytes, group.reclaimableBytes)
    }

    @Test fun duplicateKeeperBreaksAddedTiesBySmallestId() {
        val first = item(id = 9, addedAt = 100)
        val second = item(id = 3, addedAt = 100)
        val suggestions = CleanupUseCase.suggest(
            listOf(first, second),
            listOf(record(first, contentHash = "same"), record(second, contentHash = "same")),
        )
        val group = suggestions.duplicateGroups.single()
        assertEquals(second, group.keeper)
        assertEquals(listOf(second, first), group.items)
    }

    @Test fun threeCopiesFormOneGroupAndNeverGroupUniqueHashes() {
        val first = item(id = 1, addedAt = 100)
        val second = item(id = 2, addedAt = 200)
        val third = item(id = 3, addedAt = 300)
        val lone = item(id = 4, addedAt = 400)
        val unhashed = item(id = 5, addedAt = 500)
        val suggestions = CleanupUseCase.suggest(
            listOf(first, second, third, lone, unhashed),
            listOf(
                record(first, contentHash = "same"),
                record(second, contentHash = "same"),
                record(third, contentHash = "same"),
                record(lone, contentHash = "unique"),
                record(unhashed, contentHash = null),
            ),
        )
        val group = suggestions.duplicateGroups.single()
        assertEquals(listOf(first, second, third), group.items)
        assertEquals(first, group.keeper)
        assertEquals(first.sizeBytes * 2, group.reclaimableBytes)
    }

    @Test fun duplicateGroupsOrderByReclaimableSpaceThenNewestKeeper() {
        val bigFirst = item(id = 11, addedAt = 0, sizeBytes = 20_000)
        val bigSecond = item(id = 12, addedAt = 1, sizeBytes = 20_000)
        val bigThird = item(id = 13, addedAt = 2, sizeBytes = 20_000)
        val newerKeeper = item(id = 21, addedAt = 3_000)
        val newerOther = item(id = 22, addedAt = 4_000)
        val olderKeeper = item(id = 31, addedAt = 1_000)
        val olderOther = item(id = 32, addedAt = 2_000)
        val suggestions = CleanupUseCase.suggest(
            listOf(olderKeeper, olderOther, newerKeeper, newerOther, bigFirst, bigSecond, bigThird),
            listOf(
                record(bigFirst, contentHash = "big"), record(bigSecond, contentHash = "big"),
                record(bigThird, contentHash = "big"),
                record(newerKeeper, contentHash = "newer"), record(newerOther, contentHash = "newer"),
                record(olderKeeper, contentHash = "older"), record(olderOther, contentHash = "older"),
            ),
        )
        assertEquals(
            listOf(11L, 21L, 31L),
            suggestions.duplicateGroups.map { it.keeper.id },
        )
        assertEquals(3, suggestions.duplicateGroups[0].items.size)
    }

    @Test fun staleRecordsNeverSuggestDuplicates() {
        val sizeChanged = item(id = 1, addedAt = 100)
        val sizeChangedCopy = item(id = 2, addedAt = 200)
        val modifiedChanged = item(id = 3, addedAt = 300)
        val modifiedChangedCopy = item(id = 4, addedAt = 400)
        val suggestions = CleanupUseCase.suggest(
            listOf(sizeChanged, sizeChangedCopy, modifiedChanged, modifiedChangedCopy),
            listOf(
                record(sizeChanged, contentHash = "same"),
                record(sizeChangedCopy, contentHash = "same", sizeBytes = 999),
                record(modifiedChanged, contentHash = "also-same"),
                record(modifiedChangedCopy, contentHash = "also-same", modifiedAt = 999),
            ),
        )
        assertTrue(suggestions.duplicateGroups.isEmpty())
    }

    @Test fun videosFormDuplicateGroupsByContentHash() {
        val early = item(id = 1, addedAt = 100, video = true, sizeBytes = 5_000)
        val late = item(id = 2, addedAt = 200, video = true, sizeBytes = 5_000)
        val suggestions = CleanupUseCase.suggest(
            listOf(late, early),
            listOf(record(early, contentHash = "same"), record(late, contentHash = "same")),
        )
        val group = suggestions.duplicateGroups.single()
        assertEquals(listOf(early, late), group.items)
    }

    @Test fun photosWithoutDHashStillFormDuplicateGroups() {
        val early = item(id = 1, addedAt = 100)
        val late = item(id = 2, addedAt = 200)
        val suggestions = CleanupUseCase.suggest(
            listOf(late, early),
            listOf(
                record(early, contentHash = "same", perceptualHash = null),
                record(late, contentHash = "same", perceptualHash = null),
            ),
        )
        assertEquals(listOf(early, late), suggestions.duplicateGroups.single().items)
        assertTrue(suggestions.similarGroups.isEmpty())
    }

    // --- Similar Groups ---

    @Test fun photosWithinTenSecondsAndThresholdFormOneRun() {
        val first = item(id = 1, addedAt = 0)
        val second = item(id = 2, addedAt = 4_000)
        val third = item(id = 3, addedAt = 8_000)
        val suggestions = CleanupUseCase.suggest(
            listOf(third, first, second),
            listOf(
                record(first, perceptualHash = 0L),
                record(second, perceptualHash = 1L),
                record(third, perceptualHash = 1L),
            ),
        )
        assertEquals(listOf(first, second, third), suggestions.similarGroups.single().items)
    }

    @Test fun similarWindowIsExactlyTenSeconds() {
        val close = item(id = 1, addedAt = 0)
        val closeCopy = item(id = 2, addedAt = 10_000)
        val far = item(id = 3, addedAt = 100_000)
        val farCopy = item(id = 4, addedAt = 110_001)
        val suggestions = CleanupUseCase.suggest(
            listOf(close, closeCopy, far, farCopy),
            listOf(
                record(close), record(closeCopy),
                record(far, perceptualHash = 100L), record(farCopy, perceptualHash = 100L),
            ),
        )
        assertEquals(listOf(listOf(close, closeCopy)), suggestions.similarGroups.map { it.items })
    }

    @Test fun similarThresholdIsExactlyTenBits() {
        val atThreshold = item(id = 1, addedAt = 0)
        val atThresholdCopy = item(id = 2, addedAt = 5_000)
        val beyondThreshold = item(id = 3, addedAt = 100_000)
        val beyondThresholdCopy = item(id = 4, addedAt = 105_000)
        val suggestions = CleanupUseCase.suggest(
            listOf(atThreshold, atThresholdCopy, beyondThreshold, beyondThresholdCopy),
            listOf(
                record(atThreshold, perceptualHash = 0L),
                record(atThresholdCopy, perceptualHash = (1L shl 10) - 1),
                record(beyondThreshold, perceptualHash = 0L),
                record(beyondThresholdCopy, perceptualHash = (1L shl 11) - 1),
            ),
        )
        assertEquals(
            listOf(atThreshold, atThresholdCopy),
            suggestions.similarGroups.single().items,
        )
    }

    @Test fun similarRunsChainThroughCloseNeighbours() {
        val start = item(id = 1, addedAt = 0)
        val bridge = item(id = 2, addedAt = 5_000)
        val end = item(id = 3, addedAt = 10_000)
        val suggestions = CleanupUseCase.suggest(
            listOf(start, bridge, end),
            listOf(
                record(start, perceptualHash = 0L),
                record(bridge, perceptualHash = (1L shl 10) - 1),
                record(end, perceptualHash = (1L shl 20) - 1),
            ),
        )
        assertEquals(listOf(start, bridge, end), suggestions.similarGroups.single().items)
    }

    @Test fun videosNeverJoinSimilarRunsButDoNotBreakThem() {
        val before = item(id = 1, addedAt = 0)
        val between = item(id = 2, addedAt = 3_000, video = true)
        val after = item(id = 3, addedAt = 6_000)
        val suggestions = CleanupUseCase.suggest(
            listOf(before, between, after),
            listOf(record(before), record(between), record(after)),
        )
        assertEquals(listOf(before, after), suggestions.similarGroups.single().items)
    }

    @Test fun photosWithoutUsableAnalysisTakePartInNoRunButBreakNone() {
        val before = item(id = 1, addedAt = 0)
        val unanalyzed = item(id = 2, addedAt = 4_000)
        val stale = item(id = 3, addedAt = 12_000)
        val after = item(id = 4, addedAt = 8_000)
        val suggestions = CleanupUseCase.suggest(
            listOf(before, unanalyzed, stale, after),
            listOf(
                record(before),
                record(stale, modifiedAt = 999),
                record(after),
            ),
        )
        assertEquals(listOf(before, after), suggestions.similarGroups.single().items)
    }

    @Test fun similarGroupsListNewestRunFirst() {
        val oldestFirst = item(id = 1, addedAt = 1_000_000)
        val oldestSecond = item(id = 2, addedAt = 1_004_000)
        val middleFirst = item(id = 3, addedAt = 2_000_000)
        val middleSecond = item(id = 4, addedAt = 2_004_000)
        val newestFirst = item(id = 5, addedAt = 3_000_000)
        val newestSecond = item(id = 6, addedAt = 3_004_000)
        val suggestions = CleanupUseCase.suggest(
            listOf(oldestFirst, oldestSecond, middleFirst, middleSecond, newestFirst, newestSecond),
            listOf(
                record(oldestFirst, perceptualHash = 10L), record(oldestSecond, perceptualHash = 10L),
                record(middleFirst, perceptualHash = 20L), record(middleSecond, perceptualHash = 20L),
                record(newestFirst, perceptualHash = 30L), record(newestSecond, perceptualHash = 30L),
            ),
        )
        assertEquals(
            listOf(
                listOf(newestFirst, newestSecond),
                listOf(middleFirst, middleSecond),
                listOf(oldestFirst, oldestSecond),
            ),
            suggestions.similarGroups.map { it.items },
        )
    }

    // --- Large videos ---

    @Test fun largeVideosStartAtOneHundredMegabytes() {
        val exactlyHundred = item(id = 1, addedAt = 100, video = true, sizeBytes = 100L * 1024 * 1024)
        val oneByteLess = item(id = 2, addedAt = 200, video = true, sizeBytes = 100L * 1024 * 1024 - 1)
        val hugePhoto = item(id = 3, addedAt = 300, sizeBytes = 200L * 1024 * 1024)
        val suggestions = CleanupUseCase.suggest(
            listOf(exactlyHundred, oneByteLess, hugePhoto),
            emptyList(),
        )
        assertEquals(listOf(exactlyHundred), suggestions.largeVideos)
    }

    @Test fun largeVideosOrderBySizeThenAdded() {
        val medium = item(id = 1, addedAt = 100, video = true, sizeBytes = 150L * 1024 * 1024)
        val olderOfTwo = item(id = 2, addedAt = 200, video = true, sizeBytes = 300L * 1024 * 1024)
        val newerOfTwo = item(id = 3, addedAt = 400, video = true, sizeBytes = 300L * 1024 * 1024)
        val largest = item(id = 4, addedAt = 50, video = true, sizeBytes = 500L * 1024 * 1024)
        val suggestions = CleanupUseCase.suggest(
            listOf(medium, olderOfTwo, newerOfTwo, largest),
            emptyList(),
        )
        assertEquals(listOf(largest, newerOfTwo, olderOfTwo, medium), suggestions.largeVideos)
    }

    // --- Screenshots ---

    @Test fun screenshotsMatchAlbumNameOrPathIgnoringCase() {
        val byAlbum = item(id = 1, addedAt = 100, bucket = "Screenshots", path = "Pictures/Screenshots/")
        val byPath = item(id = 2, addedAt = 200, path = "Pictures/Screenshots/")
        val byUpperCasedAlbum = item(id = 3, addedAt = 300, bucket = "SCREENSHOTS", path = "Pictures/whatever/")
        val videoShot = item(id = 4, addedAt = 400, video = true, bucket = "Screenshots", path = "Movies/")
        val recording = item(id = 5, addedAt = 500, bucket = "ScreenRecords", path = "Movies/ScreenRecords/")
        val plainPhoto = item(id = 6, addedAt = 600)
        val suggestions = CleanupUseCase.suggest(
            listOf(byAlbum, byPath, byUpperCasedAlbum, videoShot, recording, plainPhoto),
            emptyList(),
        )
        assertEquals(listOf(videoShot, byUpperCasedAlbum, byPath, byAlbum), suggestions.screenshots)
    }

    @Test fun screenshotsListNewestFirst() {
        val oldShot = item(id = 1, addedAt = 100, bucket = "Screenshots")
        val newestShot = item(id = 2, addedAt = 300, bucket = "Screenshots")
        val middleShot = item(id = 3, addedAt = 200, bucket = "Screenshots")
        val suggestions = CleanupUseCase.suggest(
            listOf(oldShot, newestShot, middleShot),
            emptyList(),
        )
        assertEquals(listOf(newestShot, middleShot, oldShot), suggestions.screenshots)
    }

    // --- Categories together ---

    @Test fun identicalPairAppearsInBothDuplicateAndSimilarCategories() {
        val first = item(id = 1, addedAt = 0)
        val second = item(id = 2, addedAt = 5_000)
        val suggestions = CleanupUseCase.suggest(
            listOf(first, second),
            listOf(
                record(first, contentHash = "same"),
                record(second, contentHash = "same"),
            ),
        )
        assertEquals(listOf(first, second), suggestions.duplicateGroups.single().items)
        assertEquals(listOf(first, second), suggestions.similarGroups.single().items)
    }

    @Test fun suggestionsDoNotDependOnInputOrder() {
        val first = item(id = 1, addedAt = 100)
        val second = item(id = 2, addedAt = 200)
        val burstFirst = item(id = 3, addedAt = 1_000_000)
        val burstSecond = item(id = 4, addedAt = 1_005_000)
        val video = item(id = 5, addedAt = 300, video = true, sizeBytes = 150L * 1024 * 1024)
        val screenshot = item(id = 6, addedAt = 400, bucket = "Screenshots", path = "Pictures/Screenshots/")
        val analysis = listOf(
            record(first, contentHash = "same", perceptualHash = 0L),
            record(second, contentHash = "same", perceptualHash = (1L shl 20) - 1),
            record(burstFirst, perceptualHash = 20L),
            record(burstSecond, perceptualHash = 22L),
        )
        val items = listOf(first, second, burstFirst, burstSecond, video, screenshot)

        val suggestions = CleanupUseCase.suggest(items, analysis)
        val reordered = CleanupUseCase.suggest(items.reversed(), analysis.reversed())

        assertEquals(reordered, suggestions)
        assertEquals(listOf(first, second), suggestions.duplicateGroups.single().items)
        assertEquals(listOf(burstFirst, burstSecond), suggestions.similarGroups.single().items)
        assertEquals(listOf(video), suggestions.largeVideos)
        assertEquals(listOf(screenshot), suggestions.screenshots)
    }

    @Test fun withoutItemsOrAnalysisThereIsNothingToSuggest() {
        val everything = CleanupUseCase.suggest(emptyList(), listOf(record(item(1, addedAt = 100), contentHash = "ghost")))
        assertTrue(everything.duplicateGroups.isEmpty())
        assertTrue(everything.similarGroups.isEmpty())
        assertTrue(everything.largeVideos.isEmpty())
        assertTrue(everything.screenshots.isEmpty())

        val visible = listOf(
            item(1, addedAt = 100, video = true, sizeBytes = 120L * 1024 * 1024),
            item(2, addedAt = 200, bucket = "Screenshots", path = "Pictures/Screenshots/"),
            item(3, addedAt = 300),
        )
        val withoutRecords = CleanupUseCase.suggest(visible, emptyList())
        assertTrue(withoutRecords.duplicateGroups.isEmpty())
        assertTrue(withoutRecords.similarGroups.isEmpty())
        assertEquals(1, withoutRecords.largeVideos.size)
        assertEquals(1, withoutRecords.screenshots.size)
    }

    @Test fun recordsForUnknownItemsNeverCreateGroups() {
        val visible = item(id = 1, addedAt = 100)
        val phantomKey = FavouriteKey(mediaStoreId = 999, isVideo = false)
        val phantom = record(visible, contentHash = "ghost").copy(key = phantomKey)
        val suggestions = CleanupUseCase.suggest(listOf(visible), listOf(record(visible, contentHash = "ghost"), phantom))
        assertTrue(suggestions.duplicateGroups.isEmpty())
    }

    // --- Summary ---

    @Test fun summaryCountsEveryCategoryOnceAndNeverDoubleCountsSharedItems() {
        // One large video (id 2) is at once a duplicate copy, a large video and
        // a screenshot; its keeper twin (id 1) is itself a large video. The
        // combined space counts each item exactly once.
        val keeper = item(id = 1, addedAt = 100, video = true, sizeBytes = 100L * 1024 * 1024)
        val copy = item(
            id = 2, addedAt = 200, video = true, sizeBytes = 100L * 1024 * 1024,
            bucket = "Screenshots", path = "Pictures/Screenshots/",
        )
        val similarFirst = item(id = 5, addedAt = 1_000, sizeBytes = 3_000)
        val similarSecond = item(id = 6, addedAt = 5_000, sizeBytes = 4_000)
        val lone = item(id = 7, addedAt = 600, sizeBytes = 5_000)
        val suggestions = CleanupUseCase.suggest(
            listOf(keeper, copy, similarFirst, similarSecond, lone),
            listOf(
                record(keeper, contentHash = "same"),
                record(copy, contentHash = "same"),
                record(similarFirst, perceptualHash = 0L),
                record(similarSecond, perceptualHash = 1L),
            ),
        )
        val summary = CleanupUseCase.summarize(suggestions)
        assertEquals(1, summary.duplicateGroups)
        assertEquals(1, summary.similarGroups)
        assertEquals(2, summary.largeVideos)
        assertEquals(1, summary.screenshots)
        assertEquals(keeper.sizeBytes + copy.sizeBytes, summary.reclaimableBytes)
    }

    @Test fun summarySimilarGroupsSuggestNoReclaimableSpace() {
        val first = item(id = 1, addedAt = 0, sizeBytes = 3_000)
        val second = item(id = 2, addedAt = 4_000, sizeBytes = 4_000)
        val suggestions = CleanupUseCase.suggest(
            listOf(first, second),
            listOf(record(first, perceptualHash = 0L), record(second, perceptualHash = 1L)),
        )
        val summary = CleanupUseCase.summarize(suggestions)
        assertEquals(1, summary.similarGroups)
        assertEquals(0L, summary.reclaimableBytes)
    }

    @Test fun emptySuggestionsSummarizeToNothing() {
        val summary = CleanupUseCase.summarize(CleanupSuggestions(emptyList(), emptyList(), emptyList(), emptyList()))
        assertEquals(0, summary.duplicateGroups)
        assertEquals(0, summary.similarGroups)
        assertEquals(0, summary.largeVideos)
        assertEquals(0, summary.screenshots)
        assertEquals(0L, summary.reclaimableBytes)
    }

    private fun item(
        id: Long,
        addedAt: Long,
        video: Boolean = false,
        sizeBytes: Long = 1_000,
        modifiedAt: Long = 10,
        bucket: String = "Camera",
        path: String = "DCIM/Camera/",
    ) = MediaItem(
        id = id,
        uri = "content://media/$id",
        mimeType = if (video) "video/mp4" else "image/jpeg",
        dateAdded = addedAt,
        bucketId = "bucket-$bucket",
        bucketDisplayName = bucket,
        relativePath = path,
        isVideo = video,
        sizeBytes = sizeBytes,
        dateModified = modifiedAt,
    )

    /** A record that is complete for [forItem] unless a stale field is overridden. */
    private fun record(
        forItem: MediaItem,
        contentHash: String? = null,
        perceptualHash: Long? = if (forItem.isVideo) null else 0L,
        sizeBytes: Long = forItem.sizeBytes,
        modifiedAt: Long = forItem.dateModified,
    ) = MediaAnalysisRecord(
        key = forItem.toFavouriteKey(),
        sizeBytes = sizeBytes,
        dateModified = modifiedAt,
        contentHash = contentHash,
        perceptualHash = perceptualHash,
        topics = null,
    )
}
