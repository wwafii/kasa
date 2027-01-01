package dev.wafiul.kasa.ui.debt

import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.data.repository.FakeAccountRepository
import dev.wafiul.kasa.data.repository.FakeTransactionRepository
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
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
class DebtViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)
    private lateinit var transactions: FakeTransactionRepository
    private lateinit var accounts: FakeAccountRepository
    private lateinit var viewModel: DebtViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        transactions = FakeTransactionRepository()
        accounts = FakeAccountRepository()
        viewModel = DebtViewModel(transactions, accounts, clock)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun tab_switch_and_outstanding_follow_selected_type() = runTest(dispatcher) {
        transactions.transactions.value = listOf(
            debt(id = 1, amount = 100_000L, type = TransactionType.DEBT),
            debt(id = 2, amount = 50_000L, type = TransactionType.RECEIVABLE)
        )
        val collector = launch { viewModel.uiState.collect() }
        advanceUntilIdle()
        assertEquals(TransactionType.DEBT, viewModel.uiState.value.tab)
        assertEquals(100_000L, viewModel.uiState.value.outstanding)
        assertEquals(1, viewModel.uiState.value.items.size)

        viewModel.setTab(TransactionType.RECEIVABLE)
        advanceUntilIdle()
        assertEquals(50_000L, viewModel.uiState.value.outstanding)
        assertEquals(1, viewModel.uiState.value.items.size)
        collector.cancel()
    }

    @Test
    fun recordSettlement_updates_outstanding_and_rejects_overpayment() = runTest(dispatcher) {
        accounts.accounts.value = listOf(
            AccountEntity(id = 1L, name = "BCA", type = AccountType.BANK, createdAt = 0L, updatedAt = 0L)
        )
        transactions.transactions.value = listOf(debt(id = 1, amount = 100_000L, type = TransactionType.DEBT))
        val collector = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.recordSettlement(1L, 40_000L, 1L)
        advanceUntilIdle()
        assertNull(viewModel.error.value)
        assertEquals(60_000L, viewModel.uiState.value.outstanding)
        assertEquals(1, viewModel.uiState.value.items.size)
        assertEquals(40_000L, viewModel.uiState.value.items.first().paid)

        viewModel.recordSettlement(1L, 90_000L, 1L)
        advanceUntilIdle()
        assertEquals("Pelunasan melebihi sisa atau tidak valid", viewModel.error.value)
        assertEquals(60_000L, viewModel.uiState.value.outstanding)
        collector.cancel()
    }

    private fun debt(id: Long, amount: Long, type: TransactionType) = TransactionEntity(
        id = id,
        type = type,
        status = TransactionStatus.CONFIRMED,
        direction = Direction.OUT,
        amount = amount,
        occurredAt = 0L,
        createdAt = 0L,
        updatedAt = 0L,
        counterparty = "Andi"
    )
}
