package dev.wafiul.kasa.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.kasaDataStore: DataStore<Preferences> by preferencesDataStore(name = "kasa_prefs")

@Singleton
class UserPrefs @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val monitoredPackagesOverride: Flow<Set<String>> = context.kasaDataStore.data.map { prefs ->
        prefs[MONITORED_PACKAGES_OVERRIDE] ?: emptySet()
    }

    val rawTextRetentionDays: Flow<Int> = context.kasaDataStore.data.map { prefs ->
        prefs[RAW_TEXT_RETENTION_DAYS] ?: DEFAULT_RETENTION_DAYS
    }

    val onboardingCompleted: Flow<Boolean> = context.kasaDataStore.data.map { prefs ->
        prefs[ONBOARDING_COMPLETED] ?: false
    }

    suspend fun setMonitoredPackagesOverride(packages: Set<String>) {
        context.kasaDataStore.edit { prefs ->
            prefs[MONITORED_PACKAGES_OVERRIDE] = packages
        }
    }

    /** Read-modify-write atomik di DataStore: aman untuk toggle cepat berurutan. */
    suspend fun updateMonitoredPackagesOverride(transform: (Set<String>) -> Set<String>) {
        context.kasaDataStore.edit { prefs ->
            val current = prefs[MONITORED_PACKAGES_OVERRIDE] ?: emptySet()
            prefs[MONITORED_PACKAGES_OVERRIDE] = transform(current)
        }
    }

    suspend fun setRawTextRetentionDays(days: Int) {
        require(days >= 1) { "Retention days must be positive" }
        context.kasaDataStore.edit { prefs ->
            prefs[RAW_TEXT_RETENTION_DAYS] = days
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.kasaDataStore.edit { prefs ->
            prefs[ONBOARDING_COMPLETED] = completed
        }
    }

    companion object {
        const val DEFAULT_RETENTION_DAYS = 7
        private val MONITORED_PACKAGES_OVERRIDE = stringSetPreferencesKey("monitored_packages_override")
        private val RAW_TEXT_RETENTION_DAYS = intPreferencesKey("raw_text_retention_days")
        private val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }
}
