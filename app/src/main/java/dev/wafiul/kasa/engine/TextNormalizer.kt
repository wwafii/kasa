package dev.wafiul.kasa.engine

import java.util.Locale

object TextNormalizer {
    private val WHITESPACE = Regex("""\s+""")

    fun normalizeCounterparty(value: String?): String? {
        if (value == null) return null
        return value.trim()
            .lowercase(Locale.ROOT)
            .replace(WHITESPACE, " ")
            .ifBlank { null }
    }

    fun normalizeKeyword(value: String?): String? = normalizeCounterparty(value)

    fun normalizeAccountHint(value: String?): String? {
        if (value.isNullOrBlank()) return null
        val digits = value.filter { it.isDigit() }
        return when {
            digits.length >= 4 -> digits.takeLast(4)
            digits.isNotEmpty() -> digits
            else -> value.trim().lowercase(Locale.ROOT).ifBlank { null }
        }
    }
}
