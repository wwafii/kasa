package dev.wafiul.kasa.util

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateTimeUtil {
    val DEFAULT_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")
    private val SHORT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale("id", "ID"))

    fun currentYearMonth(
        clock: Clock = Clock.systemUTC(),
        zone: ZoneId = DEFAULT_ZONE
    ): YearMonth = YearMonth.from(LocalDate.now(clock.withZone(zone)))

    fun monthRange(
        yearMonth: YearMonth,
        zone: ZoneId = DEFAULT_ZONE
    ): LongRange {
        val from = yearMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = yearMonth.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        return from..to
    }

    fun monthRange(
        clock: Clock = Clock.systemUTC(),
        zone: ZoneId = DEFAULT_ZONE,
        offsetMonths: Int = 0
    ): LongRange = monthRange(
        yearMonth = currentYearMonth(clock, zone).plusMonths(offsetMonths.toLong()),
        zone = zone
    )

    /** Waktu hingga batas bulan berikutnya, dipakai UI untuk me-refresh rentang tanpa menunggu restart. */
    fun millisUntilNextMonth(
        clock: Clock = Clock.systemUTC(),
        zone: ZoneId = DEFAULT_ZONE
    ): Long = (monthRange(currentYearMonth(clock, zone).plusMonths(1), zone).first - clock.millis())
        .coerceAtLeast(1_000L)

    fun formatShortDate(epochMillis: Long, zone: ZoneId = DEFAULT_ZONE): String =
        Instant.ofEpochMilli(epochMillis).atZone(zone).format(SHORT_DATE)
}
