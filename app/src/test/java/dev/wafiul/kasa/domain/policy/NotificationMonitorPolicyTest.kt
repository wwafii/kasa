package dev.wafiul.kasa.domain.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationMonitorPolicyTest {

    @Test
    fun empty_override_uses_all_supported_packages() {
        val supported = setOf("com.bca", "com.gojek.app")
        assertEquals(supported, NotificationMonitorPolicy.resolveWhitelist(supported, emptySet()))
    }

    @Test
    fun non_empty_override_intersects_supported_packages() {
        val supported = setOf("com.bca", "com.gojek.app")
        assertEquals(
            setOf("com.bca"),
            NotificationMonitorPolicy.resolveWhitelist(supported, setOf("com.bca", "com.unknown"))
        )
    }

    @Test
    fun override_with_no_supported_package_produces_empty_whitelist() {
        assertTrue(NotificationMonitorPolicy.resolveWhitelist(setOf("com.bca"), setOf("com.other")).isEmpty())
    }

    @Test
    fun eligible_only_for_whitelisted_non_summary_non_self_notification() {
        val whitelist = setOf("com.bca")
        assertTrue(
            NotificationMonitorPolicy.isEligible(
                sourcePackage = "com.bca",
                ownPackage = "dev.wafiul.kasa",
                isGroupSummary = false,
                whitelist = whitelist
            )
        )
        assertFalse(
            NotificationMonitorPolicy.isEligible(
                sourcePackage = "dev.wafiul.kasa",
                ownPackage = "dev.wafiul.kasa",
                isGroupSummary = false,
                whitelist = whitelist + "dev.wafiul.kasa"
            )
        )
        assertFalse(
            NotificationMonitorPolicy.isEligible(
                sourcePackage = "com.bca",
                ownPackage = "dev.wafiul.kasa",
                isGroupSummary = true,
                whitelist = whitelist
            )
        )
        assertFalse(
            NotificationMonitorPolicy.isEligible(
                sourcePackage = "com.other",
                ownPackage = "dev.wafiul.kasa",
                isGroupSummary = false,
                whitelist = whitelist
            )
        )
    }
}
