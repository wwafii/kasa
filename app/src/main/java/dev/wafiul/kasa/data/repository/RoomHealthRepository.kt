package dev.wafiul.kasa.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.domain.repository.HealthReport
import dev.wafiul.kasa.domain.repository.HealthRepository
import dev.wafiul.kasa.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomHealthRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val db: KasaDatabase
) : HealthRepository {

    override suspend fun checkHealth(): HealthReport {
        val listenerEnabled = settingsRepository.isNotificationListenerEnabled()
        val notificationGranted = settingsRepository.isNotificationPermissionGranted()
        val batteryOptimizationDisabled = isBatteryOptimizationDisabled()
        val databaseAccessible = isDatabaseAccessible()

        return HealthReport(
            notificationListenerEnabled = listenerEnabled,
            notificationPermissionGranted = notificationGranted,
            batteryOptimizationDisabled = batteryOptimizationDisabled,
            databaseAccessible = databaseAccessible,
            overallHealthy = listenerEnabled && notificationGranted && batteryOptimizationDisabled && databaseAccessible
        )
    }

    @SuppressLint("BatteryLife")
    private fun isBatteryOptimizationDisabled(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return true // Android < 6.0 tidak mengenal battery optimization
        }
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    private suspend fun isDatabaseAccessible(): Boolean = try {
        db.transactionDao().countDedup("__kasa_health_check__", 0, 0)
        true
    } catch (e: Exception) {
        false
    }
}
