package dev.wafiul.kasa.domain.repository

import android.content.Intent
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val monitoredPackagesOverride: Flow<Set<String>>
    val rawTextRetentionDays: Flow<Int>
    val onboardingCompleted: Flow<Boolean>
    val supportedPackages: Set<String>

    suspend fun setMonitoredPackagesOverride(packages: Set<String>)

    /** Toggle atomik terhadap state override terbaru (bukan snapshot UI). */
    suspend fun setPackageEnabled(packageName: String, enabled: Boolean)

    suspend fun setRawTextRetentionDays(days: Int)

    suspend fun setOnboardingCompleted(completed: Boolean)

    suspend fun isNotificationListenerEnabled(): Boolean

    suspend fun isNotificationPermissionGranted(): Boolean

    fun notificationListenerSettingsIntent(): Intent

    fun appNotificationSettingsIntent(): Intent
}
