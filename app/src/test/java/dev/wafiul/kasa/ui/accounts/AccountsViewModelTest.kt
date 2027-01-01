package dev.wafiul.kasa.ui.accounts

import dev.wafiul.kasa.data.repository.FakeAccountRepository
import dev.wafiul.kasa.data.repository.FakeSettingsRepository
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.engine.support.testAccount
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountsViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-01-15T00:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun save_validates_and_persists_account() = runTest {
        val repo = FakeAccountRepository()
        val viewModel = AccountsViewModel(repo, FakeSettingsRepository(), clock)

        assertFalse(viewModel.save(AccountInput(name = "  ", initialBalance = 0L)))
        assertEquals("Nama wajib diisi dan saldo awal tidak boleh negatif", viewModel.error.value)

        assertTrue(viewModel.save(AccountInput(name = "BCA Utama", type = AccountType.BANK, initialBalance = 1_500_000L)))
        assertEquals("BCA Utama", repo.accounts.value.single().name)
        assertEquals(1_500_000L, repo.accounts.value.single().initialBalance)

        assertTrue(viewModel.save(AccountInput(id = 1L, name = "BCA Revisi", type = AccountType.BANK, initialBalance = 1_500_000L)))
        assertEquals("BCA Revisi", repo.accounts.value.single().name)
    }

    @Test
    fun save_emits_result_only_after_persistence_and_reports_missing_account() = runTest {
        val repo = FakeAccountRepository()
        val viewModel = AccountsViewModel(repo, FakeSettingsRepository(), clock)
        val results = mutableListOf<Result<Unit>>()
        val collector = launch(dispatcher) { viewModel.saveResult.collect { results.add(it) } }

        assertTrue(viewModel.save(AccountInput(name = "BCA", initialBalance = 100_000L)))
        assertTrue(results.single().isSuccess)
        assertEquals("BCA", repo.accounts.value.single().name)

        assertTrue(viewModel.save(AccountInput(id = 99L, name = "Hilang", initialBalance = 100_000L)))
        assertTrue(results.last().isFailure)
        assertEquals("Akun tidak ditemukan", viewModel.error.value)
        collector.cancel()
    }

    @Test
    fun balances_observe_accounts_from_repository() = runTest {
        val repo = FakeAccountRepository().apply {
            accounts.value = listOf(testAccount(1L, name = "Dompet"))
        }
        val viewModel = AccountsViewModel(repo, FakeSettingsRepository(), clock)
        val collector = launch(dispatcher) { viewModel.balances.collect { } }

        assertEquals(1, viewModel.balances.value.size)
        assertEquals("Dompet", viewModel.balances.value.first().account.name)
        collector.cancel()
    }
}
