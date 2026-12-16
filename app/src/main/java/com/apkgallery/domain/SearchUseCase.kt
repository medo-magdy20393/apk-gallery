package com.apkgallery.domain

import java.text.DateFormat
import java.text.Normalizer
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.time.temporal.ChronoField
import java.util.Locale
import java.util.TimeZone

/** Albums whose names match the query, plus the Media Items matched by file name or date. */
data class SearchResults(
    val albums: List<Album>,
    val items: List<MediaItem>,
)

/**
 * Normalised names for one item list, computed once so that each keystroke
 * only normalises the query.
 */
class SearchIndex internal constructor(
    internal val items: List<MediaItem>,
    internal val normalisedItemNames: List<String>,
    internal val albums: List<Album>,
    internal val normalisedAlbumNames: List<String>,
)

/**
 * Pure Search matching. Album names and file names match case- and
 * accent-insensitively; date queries match the date a Media Item was added.
 */
object SearchUseCase {

    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val WHITESPACE = Regex("\\s+")
    private val NON_DIGITS = Regex("[^0-9]+")
    private val YEAR_QUERY = Regex("^[0-9]{4}$")

    private val MONTH_YEAR_PATTERNS = listOf(
        "MMMM uuuu", "MMM uuuu", "LLLL uuuu", "LLL uuuu",
        "uuuu MMMM", "uuuu MMM", "uuuu LLLL", "uuuu LLL",
    )

    /** Builds the reusable index of visible Media Items and their Albums. */
    fun index(items: List<MediaItem>): SearchIndex {
        val albums = AlbumsUseCase.deriveAlbums(items)
        return SearchIndex(
            items = items,
            normalisedItemNames = items.map { normalise(it.name) },
            albums = albums,
            normalisedAlbumNames = albums.map { normalise(it.name) },
        )
    }

    /**
     * Matches [query] against [index]. [now] is the reference clock for
     * "today" and "yesterday"; item dates are interpreted in [zone], like the
     * Date Group headers.
     */
    fun search(
        index: SearchIndex,
        query: String,
        now: Long,
        locale: Locale = Locale.getDefault(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): SearchResults {
        val normalisedQuery = normalise(query)
        if (normalisedQuery.isEmpty()) return SearchResults(emptyList(), emptyList())

        val albums = index.albums.filterIndexed { position, _ ->
            index.normalisedAlbumNames[position].contains(normalisedQuery)
        }

        val dateRange = parseDateRange(query.trim(), now, locale, zone)
        val items = index.items.filterIndexed { position, item ->
            index.normalisedItemNames[position].contains(normalisedQuery) ||
                (dateRange != null && item.dateAdded in dateRange)
        }
        return SearchResults(albums = albums, items = items)
    }

    /** Lower case with diacritics stripped, so "cafe" finds "Café". */
    private fun normalise(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
        return decomposed.lowercase(Locale.ROOT)
            .replace(WHITESPACE, " ")
            .trim()
    }

    private fun parseDateRange(raw: String, now: Long, locale: Locale, zone: ZoneId): EpochRange? {
        if (raw.isEmpty()) return null
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        when (normalise(raw)) {
            "today" -> return dayRange(today, zone)
            "yesterday" -> return dayRange(today.minusDays(1), zone)
        }

        if (YEAR_QUERY.matches(raw)) {
            val year = raw.toInt()
            if (year in 1..9999) {
                return rangeOf(LocalDate.of(year, 1, 1), LocalDate.of(year + 1, 1, 1), zone)
            }
        }

        parseMonthYear(raw, locale)?.let { yearMonth ->
            return rangeOf(
                yearMonth.atDay(1),
                yearMonth.plusMonths(1).atDay(1),
                zone,
            )
        }

        parseDay(raw, locale, zone)?.let { day ->
            return dayRange(day, zone)
        }
        return null
    }

    /** A month and year, in the locale's month names or as two numeric parts. */
    private fun parseMonthYear(raw: String, locale: Locale): YearMonth? {
        for (pattern in MONTH_YEAR_PATTERNS) {
            val formatter = try {
                caseInsensitiveFormatter(pattern, locale)
            } catch (_: IllegalArgumentException) {
                continue
            }
            val parsed = try {
                formatter.parse(raw)
            } catch (_: DateTimeParseException) {
                continue
            }
            if (!parsed.isSupported(ChronoField.YEAR) ||
                !parsed.isSupported(ChronoField.MONTH_OF_YEAR)
            ) continue
            return try {
                YearMonth.of(
                    parsed.get(ChronoField.YEAR),
                    parsed.get(ChronoField.MONTH_OF_YEAR),
                )
            } catch (_: DateTimeException) {
                null
            }
        }

        // Numeric month and year ("03/2024", "2024-03"); the four-digit part
        // is always the year.
        if (raw.any { it.isLetter() }) return null
        val parts = raw.split(NON_DIGITS).filter { it.isNotEmpty() }
        if (parts.size != 2) return null
        val yearIndex = parts.indexOfFirst { it.length == 4 }
        if (yearIndex == -1) return null
        val monthPart = parts[1 - yearIndex]
        if (monthPart.length > 2) return null
        val year = parts[yearIndex].toIntOrNull() ?: return null
        val month = monthPart.toIntOrNull() ?: return null
        return try {
            YearMonth.of(year, month)
        } catch (_: DateTimeException) {
            null
        }
    }

    /** A full day: header pattern, the locale's text patterns, or numeric parts in locale order. */
    private fun parseDay(raw: String, locale: Locale, zone: ZoneId): LocalDate? {
        parseHeaderDay(raw, locale)?.let { return it }
        parseLocaleDay(raw, locale, zone)?.let { return it }
        return parseNumericDay(raw, locale)
    }

    /** The header pattern from DateGroup ("d MMMM yyyy"), in the given locale. */
    private fun parseHeaderDay(raw: String, locale: Locale): LocalDate? {
        val formatter = try {
            caseInsensitiveFormatter("d MMMM uuuu", locale)
        } catch (_: IllegalArgumentException) {
            return null
        }
        return try {
            LocalDate.parse(raw, formatter)
        } catch (_: DateTimeParseException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun caseInsensitiveFormatter(pattern: String, locale: Locale): DateTimeFormatter =
        DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern(pattern)
            .toFormatter(locale)
            .withResolverStyle(ResolverStyle.STRICT)

    /** The locale's own full, long and medium date patterns. */
    private fun parseLocaleDay(raw: String, locale: Locale, zone: ZoneId): LocalDate? {
        val styles = intArrayOf(DateFormat.FULL, DateFormat.LONG, DateFormat.MEDIUM)
        for (style in styles) {
            val format = DateFormat.getDateInstance(style, locale)
            format.isLenient = false
            format.timeZone = TimeZone.getTimeZone(zone)
            val position = ParsePosition(0)
            val parsed = format.parse(raw, position) ?: continue
            if (position.index != raw.length) continue
            return parsed.toInstant().atZone(zone).toLocalDate()
        }
        return null
    }

    /** A numeric day, month and year ordered by the locale's short date pattern. */
    private fun parseNumericDay(raw: String, locale: Locale): LocalDate? {
        if (raw.any { it.isLetter() }) return null
        val parts = raw.split(NON_DIGITS).filter { it.isNotEmpty() }
        if (parts.size != 3) return null
        val order = numericFieldOrder(locale)
        if (order.size != 3) return null

        var day = -1
        var month = -1
        var year = -1
        order.forEachIndexed { index, field ->
            val part = parts[index]
            when (field) {
                'd' -> {
                    if (part.length > 2) return null
                    day = part.toInt()
                }
                'M' -> {
                    if (part.length > 2) return null
                    month = part.toInt()
                }
                'y' -> {
                    year = when (part.length) {
                        4 -> part.toInt()
                        2 -> 2000 + part.toInt()
                        else -> return null
                    }
                }
            }
        }
        return try {
            LocalDate.of(year, month, day)
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun numericFieldOrder(locale: Locale): List<Char> {
        val format = DateFormat.getDateInstance(DateFormat.SHORT, locale)
        val pattern = (format as? SimpleDateFormat)?.toPattern() ?: "d/M/y"
        val order = mutableListOf<Char>()
        for (symbol in pattern) {
            val field = when (symbol) {
                'd' -> 'd'
                'M', 'L' -> 'M'
                'y', 'u' -> 'y'
                else -> null
            }
            if (field != null && field !in order) order.add(field)
        }
        return order
    }

    private class EpochRange(
        private val startInclusive: Long,
        private val endExclusive: Long,
    ) {
        operator fun contains(timestamp: Long): Boolean =
            timestamp >= startInclusive && timestamp < endExclusive
    }

    private fun dayRange(date: LocalDate, zone: ZoneId): EpochRange =
        rangeOf(date, date.plusDays(1), zone)

    private fun rangeOf(start: LocalDate, endExclusive: LocalDate, zone: ZoneId): EpochRange =
        EpochRange(
            startInclusive = start.atStartOfDay(zone).toInstant().toEpochMilli(),
            endExclusive = endExclusive.atStartOfDay(zone).toInstant().toEpochMilli(),
        )
}
