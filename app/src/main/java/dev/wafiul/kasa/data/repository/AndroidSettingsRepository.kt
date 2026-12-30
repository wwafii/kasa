package dev.wafiul.kasa.data.repository

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.wafiul.kasa.data.local.datastore.UserPrefs
import dev.wafiul.kasa.domain.repository.SettingsRepository
import dev.wafiul.kasa.parser.ParserRegistry
import dev.wafiul.kasa.service.KasaNotificationListenerService
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userPrefs: UserPrefs,
    private val parserRegistry: ParserRegistry
) : SettingsRepository {

    override val monitoredPackagesOverride: Flow<Set<String>> = userPrefs.monitoredPackagesOverride
    override val rawTextRetentionDays: Flow<Int> = userPrefs.rawTextRetentionDays
    override val onboardingCompleted: Flow<Boolean> = userPrefs.onboardingCompleted
    override val supportedPackages: Set<String> = parserRegistry.supportedPackages

    override suspend fun setMonitoredPackagesOverride(packages: Set<String>) =
        userPrefs.setMonitoredPackagesOverride(packages intersect supportedPackages)

    override suspend fun setRawTextRetentionDays(days: Int) =
        userPrefs.setRawTextRetentionDays(days)

    override suspend fun setOnboardingCompleted(completed: Boolean) =
        userPrefs.setOnboardingCompleted(completed)

    override fun isNotificationListenerEnabled(): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
        val listener = ComponentName(context, KasaNotificationListenerService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == listener }
    }

    override fun isNotificationPermissionGranted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    override fun notificationListenerSettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

    override fun appNotificationSettingsIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.parse("package:${context.packageName}")
            }
        }
}
