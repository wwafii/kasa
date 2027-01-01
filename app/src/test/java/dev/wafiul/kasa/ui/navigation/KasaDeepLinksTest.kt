package dev.wafiul.kasa.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KasaDeepLinksTest {

    @Test
    fun known_custom_scheme_uris_map_to_destinations() {
        assertEquals(KasaDestinations.INBOX, KasaDeepLinks.routeFrom("kasa://inbox"))
        assertEquals(KasaDestinations.INBOX, KasaDeepLinks.routeFrom("KASA://Inbox/?from=notification"))
        assertEquals(KasaDestinations.DASHBOARD, KasaDeepLinks.routeFrom("kasa://dashboard/"))
        assertEquals(KasaDestinations.TRANSACTIONS, KasaDeepLinks.routeFrom("kasa://transactions#recent"))
    }

    @Test
    fun unknown_or_web_uris_are_ignored() {
        assertNull(KasaDeepLinks.routeFrom(null))
        assertNull(KasaDeepLinks.routeFrom("https://kasa.app/inbox"))
        assertNull(KasaDeepLinks.routeFrom("kasa://unknown"))
        assertNull(KasaDeepLinks.routeFrom(""))
    }
}
