package com.apkgallery.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchUseCaseTest {

    private val utc: ZoneId = ZoneId.of("UTC")
    private val fixedNow = at("2026-12-16T10:00")

    private fun day(date: String, zone: ZoneId = utc): Long =
        LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun at(dateTime: String, zone: ZoneId = utc): Long =
        LocalDateTime.parse(dateTime).atZone(zone).toInstant().toEpochMilli()

    private fun item(
        id: Long,
        name: String = "img_$id.jpg",
        bucketId: String = "bucket_$id",
        albumName: String = "Album $id",
        dateAdded: Long = day("2024-01-01"),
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

    private fun search(
        query: String,
        items: List<MediaItem>,
        now: Long = fixedNow,
        locale: Locale = Locale.US,
        zone: ZoneId = utc,
    ): SearchResults = SearchUseCase.search(SearchUseCase.index(items), query, now, locale, zone)

    @Test
    fun `file names match case and accent insensitively`() {
        val photo = item(1, "Café_Photo.JPG", dateAdded = day("2024-05-05"))
        val beach = item(2, "beach.jpg", dateAdded = day("2024-05-05"))
        val items = listOf(photo, beach)

        assertEquals(listOf(1L), search("cafe", items).items.map { it.id })
        assertEquals(listOf(1L), search("CAFÉ", items).items.map { it.id })
        assertEquals(listOf(1L), search("PHOTO", items).items.map { it.id })
        assertEquals(listOf(2L), search("Beach", items).items.map { it.id })
    }

    @Test
    fun `decomposed accents in names and queries are normalised`() {
        val decomposedName = "Cafe\u0301.jpg"
        val composedQuery = "caf\u00e9"
        val items = listOf(item(1, decomposedName))

        assertEquals(listOf(1L), search("cafe", items).items.map { it.id })
        assertEquals(listOf(1L), search(composedQuery, items).items.map { it.id })
    }

    @Test
    fun `file name matching ignores surrounding whitespace and repeated spaces`() {
        val items = listOf(item(1, "My  Holiday  Photo.jpg"))

        assertEquals(listOf(1L), search("  holiday photo  ", items).items.map { it.id })
    }

    @Test
    fun `album names match case and accent insensitively and return Album results`() {
        val items = listOf(
            item(1, "a.jpg", bucketId = "b1", albumName = "Café Album"),
            item(2, "b.jpg", bucketId = "b2", albumName = "Holiday"),
        )

        val cafe = search("cafe", items)
        assertEquals(listOf("b1"), cafe.albums.map { it.bucketId })
        assertEquals(listOf("Café Album"), cafe.albums.map { it.name })
        assertTrue("Album chips are not item results", cafe.items.isEmpty())

        val holiday = search("HOLIDAY", items)
        assertEquals(listOf("b2"), holiday.albums.map { it.bucketId })
    }

    @Test
    fun `album and file matches are returned together`() {
        val items = listOf(
            item(1, "IMG_0001.jpg", bucketId = "b1", albumName = "Beach Trip"),
            item(2, "beach_sunset.jpg", bucketId = "b2", albumName = "Camera"),
        )

        val results = search("beach", items)

        assertEquals(listOf("b1"), results.albums.map { it.bucketId })
        assertEquals(listOf(2L), results.items.map { it.id })
    }

    @Test
    fun `blank query yields no results`() {
        val items = listOf(item(1, "beach.jpg", albumName = "Beach"))

        assertEquals(SearchResults(emptyList(), emptyList()), search("", items))
        assertEquals(SearchResults(emptyList(), emptyList()), search("   ", items))
    }

    @Test
    fun `four digit year matches items added in that year including boundaries`() {
        val items = listOf(
            item(1, dateAdded = at("2023-12-31T23:59")),
            item(2, dateAdded = at("2024-01-01T00:00")),
            item(3, dateAdded = at("2024-12-31T23:59")),
            item(4, dateAdded = at("2025-01-01T00:00")),
        )

        val results = search("2024", items)

        assertEquals(listOf(2L, 3L), results.items.map { it.id })
    }

    @Test
    fun `month and year matches items added in that month`() {
        val items = listOf(
            item(1, dateAdded = at("2024-02-29T23:59")),
            item(2, dateAdded = at("2024-03-01T00:00")),
            item(3, dateAdded = at("2024-03-31T23:59")),
            item(4, dateAdded = at("2024-04-01T00:00")),
            item(5, dateAdded = at("2025-03-15T12:00")),
        )

        assertEquals(listOf(2L, 3L), search("March 2024", items).items.map { it.id })
        assertEquals(listOf(2L, 3L), search("march 2024", items).items.map { it.id })
        assertEquals(listOf(2L, 3L), search("Mar 2024", items).items.map { it.id })
        assertEquals(listOf(2L, 3L), search("MAR 2024", items).items.map { it.id })
    }

    @Test
    fun `month and year use the locale's month names`() {
        val items = listOf(
            item(1, dateAdded = at("2024-02-14T12:00")),
            item(2, dateAdded = at("2024-03-14T12:00")),
        )

        assertEquals(listOf(1L), search("février 2024", items, locale = Locale.FRANCE).items.map { it.id })
        assertEquals(listOf(1L), search("févr. 2024", items, locale = Locale.FRANCE).items.map { it.id })
        assertEquals(emptyList<Long>(), search("February 2024", items, locale = Locale.FRANCE).items.map { it.id })
    }

    @Test
    fun `numeric month and year matches that month`() {
        val items = listOf(
            item(1, dateAdded = at("2024-02-14T12:00")),
            item(2, dateAdded = at("2024-03-01T00:00")),
        )

        assertEquals(listOf(2L), search("03/2024", items).items.map { it.id })
        assertEquals(listOf(2L), search("2024-03", items).items.map { it.id })
    }

    @Test
    fun `full day in the header pattern matches that day`() {
        val items = listOf(
            item(1, dateAdded = at("2026-12-15T23:59")),
            item(2, dateAdded = at("2026-12-16T00:00")),
            item(3, dateAdded = at("2026-12-16T23:59")),
            item(4, dateAdded = at("2026-12-17T00:00")),
        )

        assertEquals(listOf(2L, 3L), search("16 December 2026", items).items.map { it.id })
        assertEquals(listOf(2L, 3L), search("16 december 2026", items).items.map { it.id })
    }

    @Test
    fun `full day in the header pattern uses the locale's month names`() {
        val items = listOf(
            item(1, dateAdded = at("2026-12-16T12:00")),
            item(2, dateAdded = at("2026-12-17T12:00")),
        )

        assertEquals(listOf(1L), search("16 décembre 2026", items, locale = Locale.FRANCE).items.map { it.id })
    }

    @Test
    fun `full day in the locale's own patterns matches that day`() {
        val items = listOf(
            item(1, dateAdded = at("2026-12-16T12:00")),
            item(2, dateAdded = at("2026-12-17T12:00")),
        )

        assertEquals(listOf(1L), search("Dec 16, 2026", items).items.map { it.id })
        assertEquals(listOf(1L), search("December 16, 2026", items).items.map { it.id })
        assertEquals(listOf(1L), search("Wednesday, December 16, 2026", items).items.map { it.id })
    }

    @Test
    fun `numeric day month year resolves by the locale's order`() {
        val items = listOf(
            item(1, dateAdded = at("2026-12-16T12:00")),
            item(2, dateAdded = at("2026-06-12T12:00")),
        )

        // US order: month/day/year.
        assertEquals(listOf(1L), search("12/16/2026", items, locale = Locale.US).items.map { it.id })
        assertTrue(search("16/12/2026", items, locale = Locale.US).items.isEmpty())

        // UK order: day/month/year.
        assertEquals(listOf(1L), search("16/12/2026", items, locale = Locale.UK).items.map { it.id })
        assertTrue(search("12/16/2026", items, locale = Locale.UK).items.isEmpty())

        // Separators other than slash still follow the locale's order.
        assertEquals(listOf(1L), search("16.12.2026", items, locale = Locale.UK).items.map { it.id })
    }

    @Test
    fun `numeric day rejects impossible dates`() {
        val items = listOf(item(1, dateAdded = at("2026-12-16T12:00")))

        assertTrue(search("31/02/2026", items, locale = Locale.UK).items.isEmpty())
        assertTrue(search("02/30/2026", items, locale = Locale.US).items.isEmpty())
    }

    @Test
    fun `today and yesterday follow the reference clock and zone`() {
        val items = listOf(
            item(1, dateAdded = at("2026-12-16T00:00")),
            item(2, dateAdded = at("2026-12-16T23:59")),
            item(3, dateAdded = at("2026-12-15T00:00")),
            item(4, dateAdded = at("2026-12-15T23:59")),
            item(5, dateAdded = at("2026-12-14T23:59")),
        )

        assertEquals(listOf(1L, 2L), search("today", items).items.map { it.id })
        assertEquals(listOf(1L, 2L), search("Today", items).items.map { it.id })
        assertEquals(listOf(3L, 4L), search("yesterday", items).items.map { it.id })
        assertEquals(listOf(3L, 4L), search("YESTERDAY", items).items.map { it.id })

        // A different clock: the next day's early hours in UTC.
        val tomorrow = at("2026-12-17T08:00")
        assertEquals(listOf(1L, 2L), search("yesterday", items, now = tomorrow).items.map { it.id })
    }

    @Test
    fun `today uses the local day in the given zone`() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val items = listOf(
            // 01:00 on 17 Dec in Tokyo.
            item(1, dateAdded = at("2026-12-16T16:00")),
            // 23:00 on 16 Dec in Tokyo.
            item(2, dateAdded = at("2026-12-16T14:00")),
        )
        val now = at("2026-12-16T20:00") // 05:00 on 17 Dec in Tokyo.

        assertEquals(listOf(1L), search("today", items, now = now, zone = tokyo).items.map { it.id })
        assertEquals(listOf(2L), search("yesterday", items, now = now, zone = tokyo).items.map { it.id })
    }

    @Test
    fun `item results are the union of file name and date matches`() {
        val items = listOf(
            item(1, "2024_beach.jpg", dateAdded = at("2020-06-01T12:00")),
            item(2, "sunset.jpg", dateAdded = at("2024-06-01T12:00")),
            item(3, "other.jpg", dateAdded = at("2024-06-02T12:00")),
        )

        assertEquals(listOf(1L, 2L, 3L), search("2024", items).items.map { it.id })
    }

    @Test
    fun `ignored folders are excluded before searching`() {
        val all = listOf(
            item(1, "beach.jpg", bucketId = "hidden", albumName = "Beach Hidden"),
            item(2, "beach.jpg", bucketId = "visible", albumName = "Beach Visible"),
            item(3, "other.jpg", bucketId = "ignored", albumName = "Ignored"),
        )
        val visible = VisibilityUseCase.visibleItems(
            items = all,
            ignoredBucketIds = setOf("ignored"),
            lockedBucketIds = setOf("hidden"),
            isUnlocked = false,
        )

        val results = search("beach", visible)

        assertEquals(listOf(2L), results.items.map { it.id })
        assertEquals(listOf("visible"), results.albums.map { it.bucketId })
    }
}
