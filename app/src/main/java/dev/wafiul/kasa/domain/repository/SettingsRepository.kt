package dev.wafiul.kasa.domain.repository

import android.content.Intent
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val monitoredPackagesOverride: Flow<Set<String>>
    val rawTextRetentionDays: Flow<Int>
    val onboardingCompleted: Flow<Boolean>
    val supportedPackages: Set<String>

    suspend fun setMonitoredPackagesOverride(packages: Set<String>)

    suspend fun setRawTextRetentionDays(days: Int)

    suspend fun setOnboardingCompleted(completed: Boolean)

    fun isNotificationListenerEnabled(): Boolean

    fun isNotificationPermissionGranted(): Boolean

    fun notificationListenerSettingsIntent(): Intent

    fun appNotificationSettingsIntent(): Intent
}
