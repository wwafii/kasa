package dev.wafiul.kasa.ui.dashboard

import dev.wafiul.kasa.data.local.dao.CashflowSummary
import dev.wafiul.kasa.data.repository.FakeTransactionRepository
import dev.wafiul.kasa.domain.model.TransactionStatus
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
    private val january = Instant.parse("2026-01-15T00:00:00Z").toEpochMilli()
    private val february = Instant.parse("2026-02-15T00:00:00Z").toEpochMilli()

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
        val clock = MutableTestClock(Instant.parse("2026-01-15T00:00:00Z"))
        repo.cashflow.value = CashflowSummary(5_000_000L, 1_250_000L)
        val recent = listOf(
            testTx(id = 1L, amount = 250_000L, status = TransactionStatus.PENDING, occurredAt = january),
            testTx(id = 2L, amount = 100_000L, occurredAt = january)
        )
        repo.transactions.value = recent + List(DashboardViewModel.RECENT_LIMIT) {
            testTx(amount = 1_000L, occurredAt = january)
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

    @Test
    fun refreshCurrentMonth_requeries_when_month_boundary_passes() = runTest {
        val repo = FakeTransactionRepository()
        val clock = MutableTestClock(Instant.parse("2026-01-15T00:00:00Z"))
        repo.transactions.value = listOf(
            testTx(id = 1L, occurredAt = january, counterparty = "Jan"),
            testTx(id = 2L, occurredAt = february, counterparty = "Feb")
        )
        val viewModel = DashboardViewModel(repo, clock)
        val collector = launch(dispatcher) { viewModel.uiState.collect { } }

        assertEquals(listOf(1L), viewModel.uiState.value.recent.map { it.id })

        clock.instant = Instant.parse("2026-02-15T00:00:00Z")
        viewModel.refreshCurrentMonth()

        assertEquals(listOf(2L), viewModel.uiState.value.recent.map { it.id })
        collector.cancel()
    }

    private class MutableTestClock(var instant: Instant) : Clock() {
        override fun getZone(): ZoneOffset = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId): Clock = MutableTestClock(instant)
        override fun instant(): Instant = instant
    }
}
