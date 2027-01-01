package dev.wafiul.kasa.ui.onboarding

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wafiul.kasa.domain.repository.CategoryRepository
import dev.wafiul.kasa.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val categoryRepository: CategoryRepository
) : ViewModel() {

    private val _listenerEnabled = MutableStateFlow(false)
    val listenerEnabled: StateFlow<Boolean> = _listenerEnabled.asStateFlow()

    private val _notificationGranted = MutableStateFlow(false)
    val notificationGranted: StateFlow<Boolean> = _notificationGranted.asStateFlow()

    private val _isCompleting = MutableStateFlow(false)
    val isCompleting: StateFlow<Boolean> = _isCompleting.asStateFlow()

    private val _completed = MutableStateFlow(false)
    val completed: StateFlow<Boolean> = _completed.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val supportedPackages: Set<String> = settingsRepository.supportedPackages

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        viewModelScope.launch {
            _listenerEnabled.value = settingsRepository.isNotificationListenerEnabled()
            _notificationGranted.value = settingsRepository.isNotificationPermissionGranted()
        }
    }

    fun listenerSettingsIntent(): Intent = settingsRepository.notificationListenerSettingsIntent()

    fun appNotificationSettingsIntent(): Intent = settingsRepository.appNotificationSettingsIntent()

    fun complete() {
        if (_isCompleting.value || _completed.value) return
        _isCompleting.value = true
        _error.value = null
        viewModelScope.launch {
            try {
                categoryRepository.seedDefaultsIfEmpty()
                settingsRepository.setOnboardingCompleted(true)
                _completed.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message ?: "Gagal menyiapkan data awal, coba lagi"
            } finally {
                _isCompleting.value = false
            }
        }
    }
}
