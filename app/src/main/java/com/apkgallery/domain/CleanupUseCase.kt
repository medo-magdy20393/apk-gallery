package com.apkgallery.domain

/** Byte-identical copies of one Media Item. [items] lists every copy, earliest added first. */
data class DuplicateGroup(
    val items: List<MediaItem>,
) {
    /** The copy Cleanup suggests keeping: the earliest added, ties by MediaStore id. */
    val keeper: MediaItem get() = items.first()

    /** Bytes freed by removing every copy except [keeper]. */
    val reclaimableBytes: Long get() = items.drop(1).sumOf { it.sizeBytes }
}

/** A burst-style run of similar Photos. Nothing is pre-selected — the user picks. */
data class SimilarGroup(
    val items: List<MediaItem>,
)

/** What Cleanup suggests, per category, for one visible snapshot. */
data class CleanupSuggestions(
    val duplicateGroups: List<DuplicateGroup>,
    val similarGroups: List<SimilarGroup>,
    val largeVideos: List<MediaItem>,
    val screenshots: List<MediaItem>,
)

/** The at-a-glance numbers atop the Cleanup screen for one visible snapshot. */
data class CleanupSummary(
    val duplicateGroups: Int,
    val similarGroups: Int,
    val largeVideos: Int,
    val screenshots: Int,
    /**
     * Bytes freed by trashing every suggested removal exactly once: duplicate
     * copies beyond their keepers, large videos and screenshots. Similar
     * groups pre-select nothing, so they suggest no removal. A Media Item
     * that appears in several categories — a screenshot that is also a large
     * video and a duplicate copy, say — is counted a single time.
     */
    val reclaimableBytes: Long,
)

/**
 * Pure Cleanup rules: visible Media Items plus Media Analysis records become
 * suggestions. The categories are independent — one Media Item may appear in
 * several. A hash-based rule reads a record only while it is still fresh for
 * its item (same key, size and modification time), and each rule requires
 * only the hash it uses: byte-identical copies group by content hash alone,
 * even when a Photo's thumbnail failed to decode and left it without a dHash.
 * A suggestion never rests on stale or missing analysis. Large videos and
 * screenshots need no analysis at all.
 */
object CleanupUseCase {

    /** The largest gap in date added between neighbouring Photos in one Similar run. Inclusive. */
    const val SIMILAR_WINDOW_MS = 10_000L

    /** The largest dHash difference between neighbouring Photos in one Similar run, in bits. Inclusive. */
    const val SIMILAR_THRESHOLD_BITS = 10

    /** A Video at or above this size counts as large. */
    const val LARGE_VIDEO_BYTES = 100L * 1024 * 1024

    private const val SCREENSHOT_MARKER = "screenshot"

    /** Earliest added first, ties by MediaStore id — the order inside a group. */
    private val addedAscending = compareBy<MediaItem> { it.dateAdded }
        .thenBy { it.id }
        .thenBy { it.isVideo }

    /** Newest first — the order of plain item lists. */
    private val addedDescending = addedAscending.reversed()

    fun suggest(
        items: List<MediaItem>,
        analysis: List<MediaAnalysisRecord>,
    ): CleanupSuggestions {
        val recordsByKey = analysis.associateBy { it.key }
        return CleanupSuggestions(
            duplicateGroups = duplicateGroups(items, recordsByKey),
            similarGroups = similarGroups(items, recordsByKey),
            largeVideos = largeVideos(items),
            screenshots = screenshots(items),
        )
    }

    /** The summary numbers for one snapshot's suggestions. */
    fun summarize(suggestions: CleanupSuggestions): CleanupSummary {
        val removable = buildList {
            suggestions.duplicateGroups.forEach { group ->
                addAll(group.items.asSequence().filterNot { it == group.keeper })
            }
            addAll(suggestions.largeVideos)
            addAll(suggestions.screenshots)
        }.distinct()
        return CleanupSummary(
            duplicateGroups = suggestions.duplicateGroups.size,
            similarGroups = suggestions.similarGroups.size,
            largeVideos = suggestions.largeVideos.size,
            screenshots = suggestions.screenshots.size,
            reclaimableBytes = removable.sumOf { it.sizeBytes },
        )
    }

    /**
     * Duplicate Groups: two or more items with the same content hash; the
     * earliest-added copy is the suggested keeper. Biggest reclaimable win
     * first, so the top group frees the most space.
     */
    private fun duplicateGroups(
        items: List<MediaItem>,
        recordsByKey: Map<FavouriteKey, MediaAnalysisRecord>,
    ): List<DuplicateGroup> =
        items.mapNotNull { item -> contentHash(item, recordsByKey)?.let { item to it } }
            .groupBy(keySelector = { it.second }, valueTransform = { it.first })
            .map { (_, copies) -> DuplicateGroup(copies.sortedWith(addedAscending)) }
            .filter { it.items.size > 1 }
            .sortedWith(
                compareByDescending<DuplicateGroup> { it.reclaimableBytes }
                    .thenByDescending { it.keeper.dateAdded }
                    .thenByDescending { it.keeper.id }
                    .thenByDescending { it.keeper.isVideo },
            )

    /**
     * Similar Groups: runs of Photos, ordered by date added, where each
     * neighbouring pair was added at most [SIMILAR_WINDOW_MS] apart and
     * their perceptual hashes differ by at most [SIMILAR_THRESHOLD_BITS]
     * bits. Videos and Photos without a usable record take part in no run
     * but do not break one; a run may therefore chain through close
     * neighbours. Newest run first.
     */
    private fun similarGroups(
        items: List<MediaItem>,
        recordsByKey: Map<FavouriteKey, MediaAnalysisRecord>,
    ): List<SimilarGroup> {
        val runOrder = compareBy<Pair<MediaItem, Long>> { it.first.dateAdded }
            .thenBy { it.first.id }
            .thenBy { it.first.isVideo }
        val photos = items.filterNot { it.isVideo }
            .mapNotNull { item -> perceptualHash(item, recordsByKey)?.let { item to it } }
            .sortedWith(runOrder)
        val runs = mutableListOf<MutableList<Pair<MediaItem, Long>>>()
        for (pair in photos) {
            val (item, hash) = pair
            val previous = runs.lastOrNull()?.lastOrNull()
            val joins = previous != null &&
                item.dateAdded - previous.first.dateAdded <= SIMILAR_WINDOW_MS &&
                hashDistance(previous.second, hash) <= SIMILAR_THRESHOLD_BITS
            if (joins) runs.last().add(pair) else runs.add(mutableListOf(pair))
        }
        return runs.filter { it.size > 1 }
            .map { run -> SimilarGroup(run.map { it.first }) }
            .sortedWith(
                compareByDescending<SimilarGroup> { it.items.last().dateAdded }
                    .thenByDescending { it.items.last().id }
                    .thenByDescending { it.items.last().isVideo },
            )
    }

    /** Large videos, biggest first, so the most space can be freed first. */
    private fun largeVideos(items: List<MediaItem>): List<MediaItem> =
        items.filter { it.isVideo && it.sizeBytes >= LARGE_VIDEO_BYTES }
            .sortedWith(
                compareByDescending<MediaItem> { it.sizeBytes }
                    .thenByDescending { it.dateAdded }
                    .thenByDescending { it.id }
                    .thenByDescending { it.isVideo },
            )

    /** Screenshots, newest first. */
    private fun screenshots(items: List<MediaItem>): List<MediaItem> =
        items.filter { isScreenshot(it) }.sortedWith(addedDescending)

    /** Best effort: the Album name or the path mentions "screenshot", in any case. */
    private fun isScreenshot(item: MediaItem): Boolean =
        SCREENSHOT_MARKER in item.bucketDisplayName.lowercase() ||
            SCREENSHOT_MARKER in item.relativePath.lowercase()

    /** The content hash of a still-fresh record — the only hash the Duplicate rule requires. */
    private fun contentHash(
        item: MediaItem,
        recordsByKey: Map<FavouriteKey, MediaAnalysisRecord>,
    ): String? =
        recordsByKey[item.toFavouriteKey()]
            .takeIf { it.isFreshFor(item) }
            ?.contentHash

    /** The dHash of a still-fresh record — the only hash the Similar rule requires. */
    private fun perceptualHash(
        item: MediaItem,
        recordsByKey: Map<FavouriteKey, MediaAnalysisRecord>,
    ): Long? =
        recordsByKey[item.toFavouriteKey()]
            .takeIf { it.isFreshFor(item) }
            ?.perceptualHash

    /**
     * The record still describes [item]: same key, size and modification
     * time. Whether a hash is present is each rule's own requirement, so a
     * Photo whose thumbnail failed to decode (a content hash but no dHash)
     * can still feed the Duplicate rule.
     */
    private fun MediaAnalysisRecord?.isFreshFor(item: MediaItem): Boolean =
        this != null && key == item.toFavouriteKey() && sizeBytes == item.sizeBytes &&
            dateModified == item.dateModified

    /** dHash bit difference between two Photos. */
    private fun hashDistance(first: Long, second: Long): Int = (first xor second).countOneBits()
}
