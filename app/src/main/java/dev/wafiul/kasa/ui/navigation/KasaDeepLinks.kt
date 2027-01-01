package dev.wafiul.kasa.ui.navigation

import java.util.Locale

/** Deep link internal aman: hanya skema `kasa://` yang dikenal yang diterima. */
object KasaDeepLinks {
    const val SCHEME = "kasa"
    const val INBOX_URI = "$SCHEME://inbox"

    fun routeFrom(rawUri: String?): String? {
        val normalized = rawUri?.substringBefore('?')?.substringBefore('#')
            ?.trimEnd('/')?.lowercase(Locale.ROOT) ?: return null
        return when (normalized) {
            "$SCHEME://inbox" -> KasaDestinations.INBOX
            "$SCHEME://dashboard" -> KasaDestinations.DASHBOARD
            "$SCHEME://transactions" -> KasaDestinations.TRANSACTIONS
            "$SCHEME://settings" -> KasaDestinations.SETTINGS
            else -> null
        }
    }
}
