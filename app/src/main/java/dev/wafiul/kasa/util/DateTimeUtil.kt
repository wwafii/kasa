package dev.wafiul.kasa.util

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateTimeUtil {
    val DEFAULT_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")
    private val SHORT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale("id", "ID"))

    fun monthRange(
        clock: Clock = Clock.systemUTC(),
        zone: ZoneId = DEFAULT_ZONE,
        offsetMonths: Int = 0
    ): LongRange {
        val today = LocalDate.now(clock.withZone(zone)).plusMonths(offsetMonths.toLong())
        val from = today.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = today.plusMonths(1).withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        return from..to
    }

    fun formatShortDate(epochMillis: Long, zone: ZoneId = DEFAULT_ZONE): String =
        Instant.ofEpochMilli(epochMillis).atZone(zone).format(SHORT_DATE)
}
