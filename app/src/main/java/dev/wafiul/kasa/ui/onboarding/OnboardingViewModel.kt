package dev.wafiul.kasa.ui.onboarding

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wafiul.kasa.domain.repository.CategoryRepository
import dev.wafiul.kasa.domain.repository.SettingsRepository
import javax.inject.Inject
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

    val supportedPackages: Set<String> = settingsRepository.supportedPackages

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        _listenerEnabled.value = settingsRepository.isNotificationListenerEnabled()
        _notificationGranted.value = settingsRepository.isNotificationPermissionGranted()
    }

    fun listenerSettingsIntent(): Intent = settingsRepository.notificationListenerSettingsIntent()

    fun appNotificationSettingsIntent(): Intent = settingsRepository.appNotificationSettingsIntent()

    fun complete() {
        viewModelScope.launch {
            categoryRepository.seedDefaultsIfEmpty()
            settingsRepository.setOnboardingCompleted(true)
        }
    }
}
