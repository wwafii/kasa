package dev.wafiul.kasa.ui.dashboard

import dev.wafiul.kasa.data.local.dao.CashflowSummary
import dev.wafiul.kasa.data.repository.FakeTransactionRepository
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun uiState_computes_monthly_net_pending_count_and_recent_transactions() = runTest {
        val repo = FakeTransactionRepository()
        val clock = Clock.fixed(Instant.parse("2026-01-15T00:00:00Z"), ZoneOffset.UTC)
        repo.cashflow.value = CashflowSummary(5_000_000L, 1_250_000L)
        val recent = listOf(
            testTx(id = 1L, amount = 250_000L, status = dev.wafiul.kasa.domain.model.TransactionStatus.PENDING, createdAt = 300L),
            testTx(id = 2L, amount = 100_000L, createdAt = 200L)
        )
        repo.transactions.value = recent + List(DashboardViewModel.RECENT_LIMIT) {
            testTx(amount = 1_000L, createdAt = 100L)
        }

        val viewModel = DashboardViewModel(repo, clock)
        val collector = launch(dispatcher) { viewModel.uiState.collect { } }
        val state = viewModel.uiState.value

        assertEquals(5_000_000L, state.income)
        assertEquals(1_250_000L, state.expense)
        assertEquals(3_750_000L, state.net)
        assertEquals(1, state.pendingCount)
        assertEquals(DashboardViewModel.RECENT_LIMIT, state.recent.size)
        collector.cancel()
    }
}
