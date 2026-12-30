package dev.wafiul.kasa.domain.policy

object NotificationMonitorPolicy {

    fun resolveWhitelist(supportedPackages: Set<String>, override: Set<String>): Set<String> =
        if (override.isEmpty()) supportedPackages else supportedPackages intersect override

    fun isEligible(
        sourcePackage: String,
        ownPackage: String,
        isGroupSummary: Boolean,
        whitelist: Set<String>
    ): Boolean = sourcePackage != ownPackage && !isGroupSummary && sourcePackage in whitelist
}
