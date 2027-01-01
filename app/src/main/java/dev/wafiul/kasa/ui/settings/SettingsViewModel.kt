package dev.wafiul.kasa.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wafiul.kasa.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _permissions = MutableStateFlow(PermissionSnapshot(false, false))
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.monitoredPackagesOverride,
        settingsRepository.rawTextRetentionDays,
        _permissions
    ) { override, retentionDays, permissions ->
        val supported = settingsRepository.supportedPackages
        val effective = if (override.isEmpty()) supported else override intersect supported
        SettingsUiState(
            supportedPackages = supported.toList(),
            enabledPackages = effective,
            retentionDays = retentionDays,
            listenerEnabled = permissions.listenerEnabled,
            notificationGranted = permissions.notificationGranted
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SettingsUiState(
            supportedPackages = settingsRepository.supportedPackages.toList(),
            enabledPackages = settingsRepository.supportedPackages,
            listenerEnabled = false,
            notificationGranted = false
        )
    )

    init {
        refreshPermissions()
    }

    fun setPackageEnabled(packageName: String, enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setPackageEnabled(packageName, enabled)
        }
    }

    fun setRetentionDays(days: Int) {
        if (days < 1 || days > 90) {
            _error.value = "Retensi harus antara 1 dan 90 hari"
            return
        }
        viewModelScope.launch {
            settingsRepository.setRawTextRetentionDays(days)
            _error.value = null
        }
    }

    fun clearError() {
        _error.value = null
    }

    fun refreshPermissions() {
        viewModelScope.launch {
            try {
                _permissions.value = PermissionSnapshot(
                    listenerEnabled = settingsRepository.isNotificationListenerEnabled(),
                    notificationGranted = settingsRepository.isNotificationPermissionGranted()
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message ?: "Gagal memuat status izin"
            }
        }
    }

    fun notificationListenerSettingsIntent() = settingsRepository.notificationListenerSettingsIntent()

    fun appNotificationSettingsIntent() = settingsRepository.appNotificationSettingsIntent()

    private data class PermissionSnapshot(
        val listenerEnabled: Boolean,
        val notificationGranted: Boolean
    )
}

data class SettingsUiState(
    val supportedPackages: List<String> = emptyList(),
    val enabledPackages: Set<String> = emptySet(),
    val retentionDays: Int = 7,
    val listenerEnabled: Boolean = false,
    val notificationGranted: Boolean = false
)
