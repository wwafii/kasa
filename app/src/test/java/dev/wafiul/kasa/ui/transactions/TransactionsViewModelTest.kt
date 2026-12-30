package dev.wafiul.kasa.ui.transactions

import dev.wafiul.kasa.data.repository.FakeAccountRepository
import dev.wafiul.kasa.data.repository.FakeCategoryRepository
import dev.wafiul.kasa.data.repository.FakeTransactionRepository
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.engine.support.testAccount
import dev.wafiul.kasa.engine.support.testTx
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
class TransactionsViewModelTest {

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
    fun addManual_validates_and_persists_confirmed_transaction() = runTest {
        val repo = FakeTransactionRepository()
        val accounts = FakeAccountRepository().apply { accounts.value = listOf(testAccount(1L)) }
        val viewModel = TransactionsViewModel(repo, accounts, FakeCategoryRepository(), clock)

        assertFalse(viewModel.addManual(ManualTransactionInput(type = TransactionType.EXPENSE, amount = 0L, accountId = 1L)))
        assertEquals("Nominal harus lebih dari 0", viewModel.error.value)

        assertTrue(viewModel.addManual(ManualTransactionInput(type = TransactionType.EXPENSE, amount = 35_000L, accountId = 1L)))
        assertEquals(1, repo.transactions.value.size)
        val stored = repo.transactions.value.first()
        assertEquals(TransactionStatus.CONFIRMED, stored.status)
        assertEquals(Direction.OUT, stored.direction)
        assertEquals(35_000L, stored.amount)
    }

    @Test
    fun addManual_rejects_transfer_without_distinct_target() = runTest {
        val repo = FakeTransactionRepository()
        val accounts = FakeAccountRepository().apply {
            accounts.value = listOf(testAccount(1L), testAccount(2L))
        }
        val viewModel = TransactionsViewModel(repo, accounts, FakeCategoryRepository(), clock)

        assertFalse(viewModel.addManual(ManualTransactionInput(TransactionType.TRANSFER, 10_000L, accountId = 1L)))
        assertEquals("Pilih akun tujuan", viewModel.error.value)
        assertFalse(viewModel.addManual(ManualTransactionInput(TransactionType.TRANSFER, 10_000L, accountId = 1L, targetAccountId = 1L)))
        assertEquals("Akun tujuan harus berbeda", viewModel.error.value)
        assertTrue(repo.transactions.value.isEmpty())
    }

    @Test
    fun filters_update_state_without_mutating_source() = runTest {
        val repo = FakeTransactionRepository().apply {
            transactions.value = listOf(
                testTx(id = 1L, type = TransactionType.EXPENSE, amount = 10_000L),
                testTx(id = 2L, type = TransactionType.INCOME, amount = 50_000L, direction = Direction.IN)
            )
        }
        val viewModel = TransactionsViewModel(repo, FakeAccountRepository(), FakeCategoryRepository(), clock)
        val collector = launch(dispatcher) { viewModel.uiState.collect { } }

        assertEquals(2, viewModel.uiState.value.transactions.size)
        viewModel.setTypeFilter(TransactionType.INCOME)
        assertEquals(TransactionType.INCOME, viewModel.uiState.value.typeFilter)
        viewModel.setQuery("kopi")
        assertEquals("kopi", viewModel.uiState.value.query)
        viewModel.shiftMonth(-1)
        assertEquals(-1, viewModel.uiState.value.monthOffset)
        collector.cancel()
    }
}
