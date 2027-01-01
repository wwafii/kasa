package dev.wafiul.kasa.ui.transactions

import dev.wafiul.kasa.data.repository.FakeAccountRepository
import dev.wafiul.kasa.data.repository.FakeCategoryRepository
import dev.wafiul.kasa.data.repository.FakeTransactionRepository
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.SplitChildInput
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
    private val january = Instant.parse("2026-01-10T00:00:00Z").toEpochMilli()
    private val december = Instant.parse("2025-12-10T00:00:00Z").toEpochMilli()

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
    fun filters_update_state_and_actually_filter_repository_rows() = runTest {
        val repo = FakeTransactionRepository().apply {
            transactions.value = listOf(
                testTx(id = 1L, type = TransactionType.EXPENSE, amount = 10_000L, occurredAt = january, counterparty = "Kopi Kenangan"),
                testTx(id = 2L, type = TransactionType.INCOME, amount = 50_000L, direction = Direction.IN, occurredAt = january + 86_400_000L, counterparty = "Gaji"),
                testTx(id = 3L, type = TransactionType.EXPENSE, amount = 20_000L, occurredAt = december, counterparty = "Kopi Tuku")
            )
        }
        val viewModel = TransactionsViewModel(repo, FakeAccountRepository(), FakeCategoryRepository(), clock)
        val collector = launch(dispatcher) { viewModel.uiState.collect { } }

        assertEquals(listOf(2L, 1L), viewModel.uiState.value.transactions.map { it.id })

        viewModel.setTypeFilter(TransactionType.EXPENSE)
        assertEquals(listOf(1L), viewModel.uiState.value.transactions.map { it.id })
        assertEquals(TransactionType.EXPENSE, viewModel.uiState.value.typeFilter)

        viewModel.setTypeFilter(null)
        viewModel.setQuery("kopi")
        assertEquals("kopi", viewModel.uiState.value.query)
        assertEquals(listOf(1L), viewModel.uiState.value.transactions.map { it.id })

        viewModel.setQuery("")
        viewModel.setAccountFilter(99L)
        assertEquals(emptyList<Long>(), viewModel.uiState.value.transactions.map { it.id })

        viewModel.setAccountFilter(null)
        viewModel.shiftMonth(-1)
        assertEquals(-1, viewModel.uiState.value.monthOffset)
        assertEquals(listOf(3L), viewModel.uiState.value.transactions.map { it.id })
        collector.cancel()
    }

    @Test
    fun splitTransaction_atomically_replaces_parent_with_balanced_children() = runTest {
        val repo = FakeTransactionRepository().apply {
            transactions.value = listOf(
                testTx(id = 1L, amount = 100_000L, occurredAt = january, status = TransactionStatus.CONFIRMED, accountId = 1L)
            )
        }
        val viewModel = TransactionsViewModel(repo, FakeAccountRepository(), FakeCategoryRepository(), clock)
        val collector = launch(dispatcher) { viewModel.uiState.collect { } }

        assertTrue(
            viewModel.splitTransaction(
                parentId = 1L,
                parts = listOf(SplitChildInput(60_000L, note = "A"), SplitChildInput(40_000L, note = "B"))
            )
        )
        val rows = repo.transactions.value
        assertEquals(3, rows.size)
        assertTrue(rows.single { it.id == 1L }.isSplitParent)
        assertEquals(listOf(60_000L, 40_000L), rows.filter { it.parentTransactionId == 1L }.map { it.amount })
        // Wadah split dikecualikan dari laporan; child leaf tetap tampil dan totalnya sama dengan induk.
        val visible = viewModel.uiState.value.transactions
        assertEquals(setOf(2L, 3L), visible.map { it.id }.toSet())
        assertEquals(100_000L, visible.sumOf { it.amount })
        collector.cancel()
    }

    @Test
    fun updateTransaction_edits_confirmed_transaction() = runTest {
        val repo = FakeTransactionRepository().apply {
            transactions.value = listOf(
                testTx(id = 1L, amount = 100_000L, occurredAt = january, status = TransactionStatus.CONFIRMED, accountId = 1L, counterparty = "Toko A")
            )
        }
        val viewModel = TransactionsViewModel(repo, FakeAccountRepository(), FakeCategoryRepository(), clock)
        val collector = launch(dispatcher) { viewModel.uiState.collect { } }

        val updated = testTx(id = 1L, amount = 150_000L, occurredAt = january, status = TransactionStatus.CONFIRMED, accountId = 1L, counterparty = "Toko B")
        assertTrue(viewModel.updateTransaction(updated))
        assertEquals(150_000L, repo.transactions.value.single { it.id == 1L }.amount)
        assertEquals("Toko B", repo.transactions.value.single { it.id == 1L }.counterparty)
        collector.cancel()
    }

    @Test
    fun updateTransaction_rejects_split_parent() = runTest {
        val repo = FakeTransactionRepository().apply {
            transactions.value = listOf(
                testTx(id = 1L, amount = 100_000L, occurredAt = january, status = TransactionStatus.CONFIRMED, accountId = 1L, isSplitParent = true)
            )
        }
        val viewModel = TransactionsViewModel(repo, FakeAccountRepository(), FakeCategoryRepository(), clock)

        val updated = testTx(id = 1L, amount = 150_000L, occurredAt = january, status = TransactionStatus.CONFIRMED, accountId = 1L)
        assertFalse(viewModel.updateTransaction(updated))
        assertEquals("Transaksi tidak dapat diedit", viewModel.error.value)
    }

    @Test
    fun deleteTransaction_soft_deletes_confirmed_transaction() = runTest {
        val repo = FakeTransactionRepository().apply {
            transactions.value = listOf(
                testTx(id = 1L, amount = 100_000L, occurredAt = january, status = TransactionStatus.CONFIRMED, accountId = 1L)
            )
        }
        val viewModel = TransactionsViewModel(repo, FakeAccountRepository(), FakeCategoryRepository(), clock)
        val collector = launch(dispatcher) { viewModel.uiState.collect { } }

        assertTrue(viewModel.deleteTransaction(1L))
        assertEquals(TransactionStatus.DELETED, repo.transactions.value.single { it.id == 1L }.status)
        collector.cancel()
    }

    @Test
    fun splitTransaction_rejects_unbalanced_parts_without_mutating_repository() = runTest {
        val original = testTx(id = 1L, amount = 100_000L, occurredAt = january, status = TransactionStatus.CONFIRMED, accountId = 1L)
        val repo = FakeTransactionRepository().apply { transactions.value = listOf(original) }
        val viewModel = TransactionsViewModel(repo, FakeAccountRepository(), FakeCategoryRepository(), clock)
        val collector = launch(dispatcher) { viewModel.uiState.collect { } }

        assertFalse(viewModel.splitTransaction(1L, listOf(SplitChildInput(60_000L), SplitChildInput(30_000L))))
        assertEquals(listOf(original), repo.transactions.value)
        assertEquals("Jumlah bagian harus sama dengan 100000", viewModel.error.value)
        collector.cancel()
    }
}
