package dev.wafiul.kasa.util

import java.text.NumberFormat
import java.util.Locale

object MoneyFormatter {
    private val LOCALE = Locale("id", "ID")

    fun formatRupiah(amount: Long): String {
        val format = NumberFormat.getIntegerInstance(LOCALE).apply {
            isGroupingUsed = true
            maximumFractionDigits = 0
        }
        return "Rp ${format.format(amount)}"
    }
}
