package com.apkgallery.domain

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DateGroup(
    val label: String,
    val items: List<MediaItem>,
)

object DateGroupUseCase {

    /** Maps item-weighted progress to the grid header cell for that Date Group. */
    fun gridCellIndexForFraction(groups: List<DateGroup>, fraction: Float): Int {
        if (groups.isEmpty()) return 0
        val total = groups.sumOf { it.items.size }
        if (total == 0) return 0
        // Keep the multiplication in Float, matching the public fraction's
        // precision (for example, 0.9f * 10 rounds to 9f).
        val target = (fraction.coerceIn(0f, 1f) * total).toInt().coerceAtMost(total - 1)
        var consumed = 0
        var cell = 0
        groups.forEach { group ->
            if (group.items.isNotEmpty() && target < consumed + group.items.size) return cell
            consumed += group.items.size
            cell += 1 + group.items.size
        }
        return groups.indices.lastOrNull()?.let { index ->
            groups.take(index).sumOf { it.items.size + 1 }
        } ?: 0
    }

    /** Maps a grid cell (including one header per group) to item-weighted progress. */
    fun fractionForGridCellIndex(groups: List<DateGroup>, gridCellIndex: Int): Float {
        val total = groups.sumOf { it.items.size }
        if (total <= 1) return 0f
        val itemIndex = gridCellToItemIndex(groups, gridCellIndex)
        // Keep every non-final item inside its own weighted interval. Float
        // rounding can otherwise turn (e.g.) 0.9f * 10 into 9 and select the
        // following group when mapping back to a header.
        return when {
            itemIndex <= 0 -> 0f
            itemIndex >= total - 1 -> 1f
            else -> (itemIndex + 0.5f) / total
        }
    }

    private fun gridCellToItemIndex(groups: List<DateGroup>, gridCellIndex: Int): Int {
        var cell = 0
        var item = 0
        groups.forEach { group ->
            if (gridCellIndex <= cell) return item
            cell++ // header
            if (gridCellIndex < cell + group.items.size) {
                return item + (gridCellIndex - cell).coerceAtLeast(0)
            }
            cell += group.items.size
            item += group.items.size
        }
        return (item - 1).coerceAtLeast(0)
    }

    fun labelAtFraction(groups: List<DateGroup>, fraction: Float): String? {
        if (groups.isEmpty()) return null
        val total = groups.sumOf { it.items.size }
        if (total == 0) return groups.first().label
        val target = (fraction.coerceIn(0f, 1f) * total).toInt().coerceAtMost(total - 1)
        var consumed = 0
        groups.forEach { group ->
            if (group.items.isNotEmpty() && target < consumed + group.items.size) return group.label
            consumed += group.items.size
        }
        return groups.last().label
    }

    fun flattenInGridOrder(groups: List<DateGroup>): List<MediaItem> =
        groups.flatMap { it.items }

    /**
     * Maps a pager index over [flattenInGridOrder] back to the LazyVerticalGrid
     * cell index. The grid interleaves one full-span header cell per group, so
     * pager index != grid index. Out-of-range indices (e.g. the item was
     * deleted while viewing) clamp to the nearest valid cell; empty groups
     * yield 0.
     */
    fun gridCellIndexForPagerIndex(groups: List<DateGroup>, pagerIndex: Int): Int {
        val total = groups.sumOf { it.items.size }
        if (total == 0) return 0
        var itemsRemaining = pagerIndex.coerceIn(0, total - 1)
        var gridCellOffset = 0
        for (group in groups) {
            gridCellOffset += 1 // header cell
            if (itemsRemaining < group.items.size) {
                return gridCellOffset + itemsRemaining
            }
            itemsRemaining -= group.items.size
            gridCellOffset += group.items.size
        }
        return gridCellOffset - 1
    }

    fun groupByDate(items: List<MediaItem>, referenceDate: Long): List<DateGroup> {
        val zone = ZoneId.systemDefault()
        val refInstant = Instant.ofEpochMilli(referenceDate)
        val refZdt = ZonedDateTime.ofInstant(refInstant, zone)
        val todayStart = refZdt.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        val yesterdayStart = todayStart - 86_400_000L

        return items
            .sortedByDescending { it.dateAdded }
            .groupBy { item ->
                val instant = Instant.ofEpochMilli(item.dateAdded)
                val zdt = ZonedDateTime.ofInstant(instant, zone)
                zdt.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
            }
            .toSortedMap(compareByDescending { it })
            .map { (dayTs, dayItems) ->
                val label = when (dayTs) {
                    todayStart -> "Today"
                    yesterdayStart -> "Yesterday"
                    else -> formatDate(dayTs)
                }
                DateGroup(label = label, items = dayItems)
            }
    }

    private fun formatDate(timestamp: Long): String {
        val instant = Instant.ofEpochMilli(timestamp)
        val zdt = ZonedDateTime.ofInstant(instant, ZoneId.systemDefault())
        return zdt.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault()))
    }
}
