package dev.wafiul.kasa.util

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class DateTimeUtilTest {

    @Test
    fun monthRange_covers_exact_jakarta_month_across_year_boundary() {
        val clock = Clock.fixed(Instant.parse("2026-01-31T17:30:00Z"), ZoneOffset.UTC)
        val range = DateTimeUtil.monthRange(clock)
        assertEquals(Instant.parse("2026-01-31T17:00:00Z").toEpochMilli(), range.first)
        assertEquals(Instant.parse("2026-02-28T16:59:59.999Z").toEpochMilli(), range.last)
    }

    @Test
    fun monthRange_offsetMonths_moves_to_previous_month() {
        val clock = Clock.fixed(Instant.parse("2026-01-31T17:30:00Z"), ZoneOffset.UTC)
        val range = DateTimeUtil.monthRange(clock, offsetMonths = -1)
        assertEquals(Instant.parse("2025-12-31T17:00:00Z").toEpochMilli(), range.first)
        assertEquals(Instant.parse("2026-01-31T16:59:59.999Z").toEpochMilli(), range.last)
    }

    @Test
    fun formatShortDate_uses_indonesian_locale_in_jakarta_zone() {
        assertEquals("1 Feb", DateTimeUtil.formatShortDate(Instant.parse("2026-01-31T17:00:00Z").toEpochMilli()))
    }
}
