package com.apkgallery.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DateGroupTest {

    @Test
    fun `groups by date added newest day first within day newest item first`() {
        val dayMs = 86_400_000L
        val base = 1_772_582_400_000L
        val referenceNow = base + 43_200_000L

        val items = listOf(
            MediaItem(3, "u3", "image/jpeg", base - 2 * dayMs + 5_000, "b", "A", "", false),
            MediaItem(1, "u1", "image/jpeg", base + 5_000, "b", "A", "", false),
            MediaItem(4, "u4", "image/jpeg", base - dayMs + 5_000, "b", "A", "", false),
            MediaItem(2, "u2", "image/jpeg", base + 1_000, "b", "A", "", false),
        )

        val groups = DateGroupUseCase.groupByDate(items, referenceNow)

        assertEquals(3, groups.size)

        assertEquals("Today", groups[0].label)
        assertEquals("Yesterday", groups[1].label)

        val thirdLabel = groups[2].label
        assertNotEquals("Today", thirdLabel)
        assertNotEquals("Yesterday", thirdLabel)
        assertTrue(thirdLabel.isNotBlank())

        assertEquals(2, groups[0].items.size)
        assertEquals(1L, groups[0].items[0].id)
        assertEquals(2L, groups[0].items[1].id)
    }

    @Test
    fun `items within same day ordered newest first`() {
        val base = 1_772_582_400_000L
        val referenceNow = base + 43_200_000L

        val items = listOf(
            MediaItem(5, "u5", "image/jpeg", base + 5_000, "b", "A", "", false),
            MediaItem(3, "u3", "image/jpeg", base + 15_000, "b", "A", "", false),
            MediaItem(1, "u1", "image/jpeg", base + 25_000, "b", "A", "", false),
        )

        val groups = DateGroupUseCase.groupByDate(items, referenceNow)

        assertEquals(1, groups.size)
        assertEquals(1L, groups[0].items[0].id)
        assertEquals(3L, groups[0].items[1].id)
        assertEquals(5L, groups[0].items[2].id)
    }

    @Test
    fun `grid cell index accounts for date headers`() {
        fun item(id: Long) = MediaItem(id, "u$id", "image/jpeg", 1000, "b", "A", "", false)
        // Group 0: 2 items -> cells 0(header),1,2 ; Group 1: 1 item -> cells 3(header),4
        val groups = listOf(
            DateGroup("Today", listOf(item(1), item(2))),
            DateGroup("Yesterday", listOf(item(3))),
        )

        assertEquals(1, DateGroupUseCase.gridCellIndexForPagerIndex(groups, 0))
        assertEquals(2, DateGroupUseCase.gridCellIndexForPagerIndex(groups, 1))
        assertEquals(4, DateGroupUseCase.gridCellIndexForPagerIndex(groups, 2))
    }

    @Test
    fun `grid cell index clamps out of range and handles empty`() {
        fun item(id: Long) = MediaItem(id, "u$id", "image/jpeg", 1000, "b", "A", "", false)
        val groups = listOf(DateGroup("Today", listOf(item(1), item(2))))

        assertEquals(2, DateGroupUseCase.gridCellIndexForPagerIndex(groups, 99))
        assertEquals(1, DateGroupUseCase.gridCellIndexForPagerIndex(groups, -1))
        assertEquals(0, DateGroupUseCase.gridCellIndexForPagerIndex(emptyList(), 0))
        assertEquals(0, DateGroupUseCase.gridCellIndexForPagerIndex(listOf(DateGroup("Today", emptyList())), 0))
    }

    @Test
    fun `scrubber fraction maps by item weight to group header`() {
        fun items(start: Long, count: Int) = (start until start + count).map {
            MediaItem(it, "u$it", "image/jpeg", 1000, "b", "A", "", false)
        }
        val groups = listOf(
            DateGroup("A", items(1, 1)),
            DateGroup("B", items(2, 8)),
            DateGroup("C", items(10, 1)),
        )
        assertEquals(0, DateGroupUseCase.gridCellIndexForFraction(groups, 0f))
        assertEquals(2, DateGroupUseCase.gridCellIndexForFraction(groups, 0.5f))
        assertEquals(11, DateGroupUseCase.gridCellIndexForFraction(groups, 1f))
        assertEquals(0, DateGroupUseCase.gridCellIndexForFraction(groups, -1f))
        assertEquals(11, DateGroupUseCase.gridCellIndexForFraction(groups, 2f))
        assertEquals(11, DateGroupUseCase.gridCellIndexForFraction(groups, 0.9f))
        assertEquals(0, DateGroupUseCase.gridCellIndexForFraction(emptyList(), 0.5f))
        assertEquals(0, DateGroupUseCase.gridCellIndexForFraction(listOf(DateGroup("empty", emptyList())), 0.5f))
    }

    @Test
    fun `scrubber grid cell progress accounts for header cells and clamps`() {
        fun items(start: Long, count: Int) = (start until start + count).map {
            MediaItem(it, "u$it", "image/jpeg", 1000, "b", "A", "", false)
        }
        val groups = listOf(DateGroup("A", items(1, 1)), DateGroup("B", items(2, 2)))
        assertEquals(0f, DateGroupUseCase.fractionForGridCellIndex(groups, 0))
        assertEquals(0f, DateGroupUseCase.fractionForGridCellIndex(groups, 1))
        assertEquals(0.5f, DateGroupUseCase.fractionForGridCellIndex(groups, 3))
        assertEquals(1f, DateGroupUseCase.fractionForGridCellIndex(groups, 4))
        assertEquals(1f, DateGroupUseCase.fractionForGridCellIndex(groups, 99))
        assertEquals(2, DateGroupUseCase.gridCellIndexForFraction(groups, 1f / 3f))
    }

    @Test
    fun `date group header fraction round trips across one eight one groups`() {
        fun items(start: Long, count: Int) = (start until start + count).map {
            MediaItem(it, "u$it", "image/jpeg", 1000, "b", "A", "", false)
        }
        val groups = listOf(
            DateGroup("A", items(1, 1)),
            DateGroup("B", items(2, 8)),
            DateGroup("C", items(10, 1)),
        )
        val headers = listOf(0, 2, 11)
        headers.forEach { header ->
            val fraction = DateGroupUseCase.fractionForGridCellIndex(groups, header)
            assertEquals(header, DateGroupUseCase.gridCellIndexForFraction(groups, fraction))
        }
    }

    @Test
    fun `scrubber label follows item weighted groups and boundaries`() {
        fun items(start: Long, count: Int) = (start until start + count).map {
            MediaItem(it, "u$it", "image/jpeg", 1000, "b", "A", "", false)
        }
        val groups = listOf(DateGroup("A", items(1, 1)), DateGroup("B", items(2, 50)), DateGroup("C", items(52, 1)))
        assertEquals("A", DateGroupUseCase.labelAtFraction(groups, 0f))
        assertEquals("B", DateGroupUseCase.labelAtFraction(groups, 0.5f))
        assertEquals("C", DateGroupUseCase.labelAtFraction(groups, 1f))
        assertEquals(null, DateGroupUseCase.labelAtFraction(emptyList(), 0.5f))
    }

    @Test
    fun `empty items yields empty groups`() {
        val groups = DateGroupUseCase.groupByDate(emptyList(), 1_772_582_400_000L)
        assertTrue(groups.isEmpty())
    }

    @Test
    fun `single item labelled Today when on reference day`() {
        val base = 1_772_582_400_000L
        val referenceNow = base + 43_200_000L

        val items = listOf(
            MediaItem(1, "u1", "image/jpeg", base + 10_000, "b", "A", "", false),
        )

        val groups = DateGroupUseCase.groupByDate(items, referenceNow)

        assertEquals(1, groups.size)
        assertEquals("Today", groups[0].label)
    }

    @Test
    fun `single item labelled Yesterday when one day before reference`() {
        val dayMs = 86_400_000L
        val base = 1_772_582_400_000L
        val referenceNow = base + 43_200_000L

        val items = listOf(
            MediaItem(1, "u1", "image/jpeg", base - dayMs + 10_000, "b", "A", "", false),
        )

        val groups = DateGroupUseCase.groupByDate(items, referenceNow)

        assertEquals(1, groups.size)
        assertEquals("Yesterday", groups[0].label)
    }

    @Test
    fun `flattenInGridOrder preserves grid display order`() {
        val groups = listOf(
            DateGroup(label = "Today", items = listOf(
                MediaItem(1, "u1", "image/jpeg", 100, "b", "A", "", false),
                MediaItem(2, "u2", "image/jpeg", 90, "b", "A", "", false),
            )),
            DateGroup(label = "Yesterday", items = listOf(
                MediaItem(3, "u3", "image/jpeg", 80, "b", "A", "", false),
            )),
            DateGroup(label = "10 July 2026", items = listOf(
                MediaItem(4, "u4", "image/jpeg", 70, "b", "A", "", false),
                MediaItem(5, "u5", "image/jpeg", 60, "b", "A", "", false),
                MediaItem(6, "u6", "image/jpeg", 50, "b", "A", "", false),
            )),
        )

        val flat = DateGroupUseCase.flattenInGridOrder(groups)

        assertEquals(6, flat.size)
        assertEquals(1L, flat[0].id)
        assertEquals(2L, flat[1].id)
        assertEquals(3L, flat[2].id)
        assertEquals(4L, flat[3].id)
        assertEquals(5L, flat[4].id)
        assertEquals(6L, flat[5].id)
    }

    @Test
    fun `flattenInGridOrder with empty groups returns empty list`() {
        val flat = DateGroupUseCase.flattenInGridOrder(emptyList())
        assertTrue(flat.isEmpty())
    }

    @Test
    fun `flattenInGridOrder with empty inner groups returns empty list`() {
        val groups = listOf(
            DateGroup(label = "A", items = emptyList()),
            DateGroup(label = "B", items = emptyList()),
        )
        val flat = DateGroupUseCase.flattenInGridOrder(groups)
        assertTrue(flat.isEmpty())
    }
}
