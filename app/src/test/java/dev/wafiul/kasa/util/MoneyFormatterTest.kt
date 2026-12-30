package dev.wafiul.kasa.util

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyFormatterTest {

    @Test
    fun formats_thousand_separator_without_decimals() {
        assertEquals("Rp 50.000", MoneyFormatter.formatRupiah(50_000L))
        assertEquals("Rp 1.250.000", MoneyFormatter.formatRupiah(1_250_000L))
        assertEquals("Rp 0", MoneyFormatter.formatRupiah(0L))
        assertEquals("Rp -1.000", MoneyFormatter.formatRupiah(-1_000L))
    }
}
