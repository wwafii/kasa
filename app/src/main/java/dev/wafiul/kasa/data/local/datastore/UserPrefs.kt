package dev.wafiul.kasa.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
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

    suspend fun setMonitoredPackagesOverride(packages: Set<String>) {
        context.kasaDataStore.edit { prefs ->
            prefs[MONITORED_PACKAGES_OVERRIDE] = packages
        }
    }

    suspend fun setRawTextRetentionDays(days: Int) {
        require(days >= 1) { "Retention days must be positive" }
        context.kasaDataStore.edit { prefs ->
            prefs[RAW_TEXT_RETENTION_DAYS] = days
        }
    }

    companion object {
        const val DEFAULT_RETENTION_DAYS = 7
        private val MONITORED_PACKAGES_OVERRIDE = stringSetPreferencesKey("monitored_packages_override")
        private val RAW_TEXT_RETENTION_DAYS = intPreferencesKey("raw_text_retention_days")
    }
}
