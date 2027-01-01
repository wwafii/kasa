package dev.wafiul.kasa.ui.settings

import dev.wafiul.kasa.data.export.BackupDto
import dev.wafiul.kasa.data.export.ImportResult
import dev.wafiul.kasa.data.repository.FakeSettingsRepository
import dev.wafiul.kasa.domain.repository.BackupRepository
import dev.wafiul.kasa.domain.repository.HealthRepository
import dev.wafiul.kasa.domain.repository.HealthReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: FakeSettingsRepository
    private lateinit var viewModel: SettingsViewModel

    private val fakeBackup = object : BackupRepository {
        override suspend fun exportJson(): BackupDto =
            BackupDto(exportedAt = 0, accounts = emptyList(), categories = emptyList(), transactions = emptyList(), rules = emptyList(), budgets = emptyList())
        override suspend fun importJson(backup: BackupDto): ImportResult = ImportResult(0, 0, 0, 0, 0)
        override suspend fun exportCsvTransactions(): String = ""
    }

    private val fakeHealth = object : HealthRepository {
        override suspend fun checkHealth(): HealthReport =
            HealthReport(true, true, true, true, true)
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = FakeSettingsRepository(supportedPackages = setOf("com.bca", "com.gojek.app"))
        repository.listenerEnabled = true
        viewModel = SettingsViewModel(repository, fakeBackup, fakeHealth, dev.wafiul.kasa.data.export.JsonBackupSerializer())
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun package_toggles_store_explicit_override_and_clear_when_all_enabled() = runTest(dispatcher) {
        val collector = launch { viewModel.uiState.collect() }
        advanceUntilIdle()
        assertEquals(setOf("com.bca", "com.gojek.app"), viewModel.uiState.value.enabledPackages)
        assertEquals(true, viewModel.uiState.value.listenerEnabled)

        viewModel.setPackageEnabled("com.gojek.app", false)
        advanceUntilIdle()
        assertEquals(setOf("com.bca"), repository.monitoredPackagesOverride.value)
        assertEquals(setOf("com.bca"), viewModel.uiState.value.enabledPackages)

        viewModel.setPackageEnabled("com.gojek.app", true)
        advanceUntilIdle()
        assertEquals(emptySet<String>(), repository.monitoredPackagesOverride.value)
        assertEquals(setOf("com.bca", "com.gojek.app"), viewModel.uiState.value.enabledPackages)
        collector.cancel()
    }

    @Test
    fun retention_validation_rejects_out_of_range() = runTest(dispatcher) {
        val collector = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.setRetentionDays(0)
        assertEquals("Retensi harus antara 1 dan 90 hari", viewModel.error.value)
        assertEquals(7, repository.rawTextRetentionDays.value)

        viewModel.setRetentionDays(14)
        advanceUntilIdle()
        assertNull(viewModel.error.value)
        assertEquals(14, viewModel.uiState.value.retentionDays)
        collector.cancel()
    }

    @Test
    fun refreshPermissions_recomputes_status() = runTest(dispatcher) {
        val collector = launch { viewModel.uiState.collect() }
        advanceUntilIdle()
        repository.listenerEnabled = false
        viewModel.refreshPermissions()
        advanceUntilIdle()
        assertEquals(false, viewModel.uiState.value.listenerEnabled)
        collector.cancel()
    }
}
