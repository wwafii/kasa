package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.dao.CONFIRM_NOT_FOUND
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TriageOutcome
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.TriageAction
import dev.wafiul.kasa.domain.policy.TriageRejection
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class TriageRepositoryTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)

    private fun account(id: Long, pkg: String? = "com.bca") = AccountEntity(
        id = id,
        name = "Account $id",
        type = AccountType.BANK,
        sourcePackage = pkg,
        isActive = true,
        createdAt = 0L,
        updatedAt = 0L
    )

    private fun tx(
        id: Long,
        type: TransactionType = TransactionType.EXPENSE,
        status: TransactionStatus = TransactionStatus.PENDING,
        direction: Direction = Direction.OUT,
        amount: Long = 50_000L,
        accountId: Long = 1L,
        counterparty: String? = "Kopi Kenangan",
        linkedId: Long? = null
    ) = TransactionEntity(
        id = id,
        type = type,
        status = status,
        direction = direction,
        amount = amount,
        occurredAt = 1_000L,
        createdAt = 1_000L,
        updatedAt = 1_000L,
        accountId = accountId,
        counterparty = counterparty,
        sourcePackage = "com.bca",
        linkedTransactionId = linkedId
    )

    @Test
    fun buildNotification_offers_smart_swap_for_deterministic_open_debt() = runTest {
        val store = FakeTriageStore(
            transactions = mutableListOf(
                tx(1L),
                tx(2L, TransactionType.DEBT, TransactionStatus.CONFIRMED, Direction.IN, 100_000L, linkedId = null)
            )
        )
        val repo = TriageRepository(store, clock)
        val data = requireNotNull(repo.buildNotification(1L))
        assertEquals(50_000L, data.amount)
        assertEquals("Kopi Kenangan", data.counterparty)
        assertEquals(listOf(TriageAction.CONFIRM_EXPENSE, TriageAction.CONFIRM_TRANSFER, TriageAction.SETTLE_DEBT), data.options.map { it.action })
    }

    @Test
    fun buildNotification_returns_null_for_non_pending_or_missing() = runTest {
        val store = FakeTriageStore(transactions = mutableListOf(tx(1L, status = TransactionStatus.CONFIRMED)))
        val repo = TriageRepository(store, clock)
        assertNull(repo.buildNotification(1L))
        assertNull(repo.buildNotification(99L))
    }

    @Test
    fun triage_applies_expense_and_is_idempotent() = runTest {
        val store = FakeTriageStore(
            transactions = mutableListOf(tx(1L)),
            accounts = mutableListOf(account(1L))
        )
        val repo = TriageRepository(store, clock)

        val first = repo.triage(1L, TriageAction.CONFIRM_EXPENSE)
        assertTrue(first is TriageOutcome.Applied)
        assertFalse((first as TriageOutcome.Applied).ruleSaved)
        assertEquals(TransactionStatus.CONFIRMED, store.transactions.single().status)
        assertEquals(TransactionType.EXPENSE, store.transactions.single().type)
        assertTrue(store.rules.isEmpty())

        assertEquals(TriageOutcome.AlreadyResolved, repo.triage(1L, TriageAction.CONFIRM_INCOME))
    }

    @Test
    fun triage_saves_rule_when_requested() = runTest {
        val store = FakeTriageStore(
            transactions = mutableListOf(tx(1L)),
            accounts = mutableListOf(account(1L))
        )
        val repo = TriageRepository(store, clock)
        val outcome = repo.triage(1L, TriageAction.CONFIRM_EXPENSE, saveRule = true) as TriageOutcome.Applied
        assertTrue(outcome.ruleSaved)
        assertEquals(1, store.rules.size)
        assertEquals("kopi kenangan", store.rules.single().matchCounterpartyContains)
        assertEquals(TransactionType.EXPENSE, store.rules.single().assignType)
    }

    @Test
    fun triage_settlement_updates_original_only_when_within_remaining_amount() = runTest {
        val store = FakeTriageStore(
            transactions = mutableListOf(
                tx(1L, TransactionType.DEBT, TransactionStatus.CONFIRMED, Direction.IN, 100_000L),
                tx(2L, amount = 100_001L, counterparty = "Kopi Kenangan")
            ),
            accounts = mutableListOf(account(1L))
        )
        val repo = TriageRepository(store, clock)

        val overpay = repo.triage(2L, TriageAction.SETTLE_DEBT)
        assertEquals(TriageOutcome.Rejected(TriageRejection.InvalidSettlement), overpay)
        assertEquals(TransactionStatus.PENDING, store.transactions[1].status)
        assertFalse(store.transactions[0].isSettled)

        store.transactions[1] = store.transactions[1].copy(amount = 50_000L)
        val partial = repo.triage(2L, TriageAction.SETTLE_DEBT)
        assertTrue(partial is TriageOutcome.Applied)
        assertEquals(1L, store.transactions[1].linkedTransactionId)
        assertFalse(store.transactions[0].isSettled)

        store.transactions += tx(3L, amount = 50_000L, counterparty = "Kopi Kenangan")
        assertTrue(repo.triage(3L, TriageAction.SETTLE_DEBT) is TriageOutcome.Applied)
        assertTrue(store.transactions[0].isSettled)
    }

    @Test
    fun triage_rejects_invalid_transfer_and_returns_not_found() = runTest {
        val store = FakeTriageStore(
            transactions = mutableListOf(tx(1L)),
            accounts = mutableListOf(account(1L))
        )
        val repo = TriageRepository(store, clock)
        assertEquals(TriageOutcome.Rejected(TriageRejection.AmbiguousTransfer), repo.triage(1L, TriageAction.CONFIRM_TRANSFER))
        assertEquals(TriageOutcome.NotFound, repo.triage(404L, TriageAction.CONFIRM_EXPENSE))
    }

    @Test
    fun triage_returns_failed_when_store_throws() = runTest {
        val throwingStore = object : TriageStore {
            override fun observePending(): kotlinx.coroutines.flow.Flow<List<TransactionEntity>> =
                kotlinx.coroutines.flow.emptyFlow()
            override suspend fun findTransactionById(id: Long): TransactionEntity? = throw IllegalStateException("db_locked")
            override suspend fun findActiveAccounts(): List<AccountEntity> = emptyList()
            override suspend fun findOpenDebtOrReceivable(type: TransactionType): List<TransactionEntity> = emptyList()
            override fun observeOpenDebtOrReceivable(type: TransactionType): kotlinx.coroutines.flow.Flow<List<TransactionEntity>> =
                kotlinx.coroutines.flow.emptyFlow()
            override suspend fun confirmPendingAndSaveRule(id: Long, updated: TransactionEntity, rule: RuleEntity?): Int = CONFIRM_NOT_FOUND
        }
        assertEquals(TriageOutcome.Failed, TriageRepository(throwingStore, clock).triage(1L, TriageAction.CONFIRM_EXPENSE))
    }
}
