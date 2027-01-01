package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.dao.CONFIRM_ALREADY_RESOLVED
import dev.wafiul.kasa.data.local.dao.CONFIRM_INVALID
import dev.wafiul.kasa.data.local.dao.CONFIRM_NOT_FOUND
import dev.wafiul.kasa.data.local.dao.CONFIRM_REJECTED_SETTLEMENT
import dev.wafiul.kasa.data.local.dao.CONFIRM_SUCCESS
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.SettlementCalculator
import dev.wafiul.kasa.domain.policy.TransactionValidator
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class FakeTriageStore(
    val transactions: MutableList<TransactionEntity> = mutableListOf(),
    val accounts: MutableList<AccountEntity> = mutableListOf(),
    val rules: MutableList<RuleEntity> = mutableListOf(),
    private val clock: Clock = Clock.fixed(java.time.Instant.parse("2026-01-01T00:00:00Z"), java.time.ZoneOffset.UTC)
) : TriageStore {

    private val pendingFlow = MutableStateFlow<List<TransactionEntity>>(emptyList())
    private val revision = MutableStateFlow(0)

    init {
        syncPending()
    }

    fun syncPending() {
        pendingFlow.value = transactions
            .filter { it.status == TransactionStatus.PENDING && !it.isSplitParent }
            .sortedByDescending { it.occurredAt }
        revision.value += 1
    }

    override fun observePending(): Flow<List<TransactionEntity>> = pendingFlow.asStateFlow()

    override fun observeOpenDebtOrReceivable(type: TransactionType): Flow<List<TransactionEntity>> =
        revision.map { findOpenDebtOrReceivable(type) }

    override suspend fun findTransactionById(id: Long): TransactionEntity? =
        transactions.firstOrNull { it.id == id }

    override suspend fun findActiveAccounts(): List<AccountEntity> =
        accounts.filter { it.isActive }

    override suspend fun findOpenDebtOrReceivable(type: TransactionType): List<TransactionEntity> =
        transactions.filter { SettlementCalculator.isOpenTarget(it) && it.type == type }

    override suspend fun confirmPendingAndSaveRule(
        id: Long,
        updated: TransactionEntity,
        rule: RuleEntity?
    ): Int {
        val index = transactions.indexOfFirst { it.id == id }
        if (index < 0) return CONFIRM_NOT_FOUND
        val current = transactions[index]
        if (current.status != TransactionStatus.PENDING) return CONFIRM_ALREADY_RESOLVED
        if (!TransactionValidator.isValid(updated)) return CONFIRM_INVALID

        val linkedId = updated.linkedTransactionId
        if (linkedId != null) {
            val original = findTransactionById(linkedId) ?: return CONFIRM_REJECTED_SETTLEMENT
            val paid = transactions
                .filter { it.linkedTransactionId == linkedId && it.status == TransactionStatus.CONFIRMED && !it.isSplitParent && it.type == original.type }
                .sumOf { it.amount }
            val allowed = SettlementCalculator.canApplyPayment(
                original = original,
                alreadyPaid = paid,
                paymentAmount = updated.amount,
                paymentType = updated.type,
                paymentDirection = updated.direction,
                paymentStatus = updated.status
            )
            if (!allowed) return CONFIRM_REJECTED_SETTLEMENT
        }

        transactions[index] = updated
        if (linkedId != null) {
            val originalIndex = transactions.indexOfFirst { it.id == linkedId }
            if (originalIndex >= 0) {
                val original = transactions[originalIndex]
                val paid = transactions
                    .filter { it.linkedTransactionId == linkedId && it.status == TransactionStatus.CONFIRMED && !it.isSplitParent && it.type == original.type }
                    .sumOf { it.amount }
                transactions[originalIndex] = original.copy(
                    isSettled = SettlementCalculator.isFullySettled(original.amount, paid),
                    updatedAt = clock.millis()
                )
            }
        }
        if (rule != null) rules += rule
        syncPending()
        return CONFIRM_SUCCESS
    }
}
