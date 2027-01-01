package dev.wafiul.kasa.ui.triage

import dev.wafiul.kasa.data.local.dao.CONFIRM_SUCCESS
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.data.repository.TriageRepository
import dev.wafiul.kasa.data.repository.TriageStore
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.TriageAction
import dev.wafiul.kasa.engine.support.testAccount
import dev.wafiul.kasa.engine.support.testTx
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
class TriageBottomSheetViewModelTest {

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
    fun bind_loads_only_matching_pending_item_and_confirm_applies_action() = runTest {
        val store = FakeTriageStore(
            rows = listOf(
                testTx(id = 5L, amount = 50_000L, status = TransactionStatus.PENDING, accountId = 1L),
                testTx(
                    id = 6L,
                    amount = 70_000L,
                    status = TransactionStatus.PENDING,
                    accountId = 1L,
                    counterparty = "Kopi Kenangan"
                ).copy(sourcePackage = "com.example.bank")
            )
        )
        val viewModel = TriageBottomSheetViewModel(TriageRepository(store, clock))
        val collector = launch(dispatcher) { viewModel.item.collect { } }
        viewModel.bind(6L)

        assertEquals(6L, viewModel.item.value?.transaction?.id)

        viewModel.setSaveRule(true)
        viewModel.confirm(TriageAction.CONFIRM_EXPENSE)

        assertEquals(TriageSheetStatus.Applied, viewModel.status.value)
        assertEquals(1, store.confirmCalls)
        assertTrue(store.savedRule)
        collector.cancel()
    }

    @Test
    fun resolve_missing_transaction_reports_failed() = runTest {
        val store = FakeTriageStore(emptyList())
        val viewModel = TriageBottomSheetViewModel(TriageRepository(store, clock))
        val collector = launch(dispatcher) { viewModel.item.collect { } }
        viewModel.bind(99L)
        viewModel.confirm(TriageAction.CONFIRM_EXPENSE)
        assertEquals(TriageSheetStatus.Failed, viewModel.status.value)
        assertEquals(0, store.confirmCalls)
        collector.cancel()
    }

    private class FakeTriageStore(rows: List<TransactionEntity>) : TriageStore {
        private val rows = MutableStateFlow(rows)
        var confirmCalls = 0
        var savedRule = false

        override fun observePending(): Flow<List<TransactionEntity>> = rows
        override suspend fun findTransactionById(id: Long): TransactionEntity? = rows.value.firstOrNull { it.id == id }
        override suspend fun findActiveAccounts(): List<AccountEntity> = listOf(testAccount(1L))
        override suspend fun findOpenDebtOrReceivable(type: TransactionType): List<TransactionEntity> = emptyList()
        override fun observeOpenDebtOrReceivable(type: TransactionType): Flow<List<TransactionEntity>> =
            MutableStateFlow(emptyList())

        override suspend fun confirmPendingAndSaveRule(
            id: Long,
            updated: TransactionEntity,
            rule: RuleEntity?
        ): Int {
            confirmCalls++
            savedRule = rule != null
            rows.value = rows.value.map { if (it.id == id) updated else it }
            return CONFIRM_SUCCESS
        }
    }
}
