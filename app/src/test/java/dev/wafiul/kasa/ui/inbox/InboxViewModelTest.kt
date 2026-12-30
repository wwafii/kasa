package dev.wafiul.kasa.ui.inbox

import dev.wafiul.kasa.data.repository.FakeTriageStore
import dev.wafiul.kasa.data.repository.FakeTransactionRepository
import dev.wafiul.kasa.data.repository.TriageRepository
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.policy.TriageAction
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InboxViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun act_confirms_with_optional_rule_and_updates_pending_items() = runTest {
        val store = FakeTriageStore(clock = clock).apply {
            accounts += testAccount(1L)
            transactions += testTx(id = 1L, status = TransactionStatus.PENDING, accountId = 1L, amount = 45_000L)
                .copy(sourcePackage = "com.bca", counterparty = "Kopi Kenangan")
            syncPending()
        }
        val triage = TriageRepository(store, clock)
        val repo = FakeTransactionRepository(triage)
        val viewModel = InboxViewModel(repo, clock)
        val collector = launch(dispatcher) { viewModel.items.collect { } }

        assertEquals(1, viewModel.items.value.size)
        assertEquals(3, viewModel.items.value.first().options.size)

        viewModel.setSaveRule(true)
        viewModel.act(1L, TriageAction.CONFIRM_EXPENSE)

        assertEquals(TransactionStatus.CONFIRMED, store.transactions.first().status)
        assertEquals(1, store.rules.size)
        assertTrue(viewModel.items.value.isEmpty())
        collector.cancel()
    }

    @Test
    fun ignore_marks_transaction_ignored() = runTest {
        val store = FakeTriageStore(clock = clock).apply {
            accounts += testAccount(1L)
            transactions += testTx(id = 2L, status = TransactionStatus.PENDING, accountId = 1L)
            syncPending()
        }
        val repo = FakeTransactionRepository(TriageRepository(store, clock)) { id, now ->
            val index = store.transactions.indexOfFirst { it.id == id }
            if (index < 0) return@FakeTransactionRepository false
            store.transactions[index] = store.transactions[index].copy(
                status = TransactionStatus.IGNORED,
                updatedAt = now
            )
            store.syncPending()
            true
        }
        val viewModel = InboxViewModel(repo, clock)
        val collector = launch(dispatcher) { viewModel.items.collect { } }

        viewModel.ignore(2L)

        assertEquals(TransactionStatus.IGNORED, store.transactions.first().status)
        assertTrue(viewModel.items.value.isEmpty())
        collector.cancel()
    }
}
