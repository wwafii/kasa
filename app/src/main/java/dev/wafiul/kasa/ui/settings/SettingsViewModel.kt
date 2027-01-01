package dev.wafiul.kasa.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wafiul.kasa.data.export.BackupDto
import dev.wafiul.kasa.data.export.ImportResult
import dev.wafiul.kasa.data.export.JsonBackupSerializer
import dev.wafiul.kasa.domain.repository.BackupRepository
import dev.wafiul.kasa.domain.repository.HealthRepository
import dev.wafiul.kasa.domain.repository.HealthReport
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
    private val settingsRepository: SettingsRepository,
    private val backupRepository: BackupRepository,
    private val healthRepository: HealthRepository,
    private val jsonSerializer: JsonBackupSerializer
) : ViewModel() {

    private val _permissions = MutableStateFlow(PermissionSnapshot(false, false))
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _healthReport = MutableStateFlow<HealthReport?>(null)
    val healthReport: StateFlow<HealthReport?> = _healthReport.asStateFlow()

    private val _backupResult = MutableStateFlow<BackupResult?>(null)
    val backupResult: StateFlow<BackupResult?> = _backupResult.asStateFlow()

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

    /** Ekspor semua data ke JSON (byte array), siap ditulis ke Uri via SAF. */
    suspend fun exportJsonBytes(): ByteArray {
        val backup = backupRepository.exportJson()
        return jsonSerializer.serialize(backup).toByteArray(Charsets.UTF_8)
    }

    /** Impor JSON dari byte array. Mengembalikan [ImportResult]. */
    suspend fun importJsonBytes(data: ByteArray): ImportResult {
        val backup = jsonSerializer.deserialize(String(data, Charsets.UTF_8))
        if (backup.version != 1) {
            throw IllegalArgumentException("Versi backup tidak didukung: ${backup.version}")
        }
        return backupRepository.importJson(backup)
    }

    /** Ekspor semua transaksi ke CSV (byte array), siap ditulis ke Uri via SAF. */
    suspend fun exportCsvBytes(): ByteArray {
        val csv = backupRepository.exportCsvTransactions()
        return csv.toByteArray(Charsets.UTF_8)
    }

    /** Jalankan pemeriksaan kesehatan OEM. */
    suspend fun checkHealth() {
        _backupResult.value = null
        _healthReport.value = healthRepository.checkHealth()
    }

    /** Ekspor JSON dan simpan hasilnya ke [BackupResult]. */
    fun exportJson() {
        viewModelScope.launch {
            try {
                _backupResult.value = BackupResult.InProgress
                val bytes = exportJsonBytes()
                _backupResult.value = BackupResult.SuccessJson(bytes.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _backupResult.value = BackupResult.Failure(e.message ?: "Gagal mengeksport JSON")
                _error.value = e.message ?: "Gagal mengeksport JSON"
            }
        }
    }

    /** Impor JSON dari byte array dan simpan hasilnya ke [BackupResult]. */
    fun importJson(data: ByteArray) {
        viewModelScope.launch {
            try {
                _backupResult.value = BackupResult.InProgress
                val result = importJsonBytes(data)
                _backupResult.value = BackupResult.SuccessImport(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _backupResult.value = BackupResult.Failure(e.message ?: "Gagal mengimpor JSON")
                _error.value = e.message ?: "Gagal mengimpor JSON"
            }
        }
    }

    /** Ekspor CSV dan simpan hasilnya ke [BackupResult]. */
    fun exportCsv() {
        viewModelScope.launch {
            try {
                _backupResult.value = BackupResult.InProgress
                val bytes = exportCsvBytes()
                _backupResult.value = BackupResult.SuccessCsv(bytes.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _backupResult.value = BackupResult.Failure(e.message ?: "Gagal mengeksport CSV")
                _error.value = e.message ?: "Gagal mengeksport CSV"
            }
        }
    }

    sealed class BackupResult {
        object InProgress : BackupResult()
        data class SuccessJson(val byteCount: Int) : BackupResult()
        data class SuccessCsv(val byteCount: Int) : BackupResult()
        data class SuccessImport(val result: ImportResult) : BackupResult()
        data class Failure(val message: String) : BackupResult()
    }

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
