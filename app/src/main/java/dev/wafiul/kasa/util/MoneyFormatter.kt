package dev.wafiul.kasa.util

import java.text.NumberFormat
import java.util.Locale

object MoneyFormatter {
    private val LOCALE = Locale("id", "ID")
    private val FORMAT: ThreadLocal<NumberFormat> = ThreadLocal.withInitial {
        NumberFormat.getIntegerInstance(LOCALE).apply {
            isGroupingUsed = true
            maximumFractionDigits = 0
        }
    }

    fun formatRupiah(amount: Long): String =
        "Rp ${FORMAT.get()!!.format(amount)}"
}
