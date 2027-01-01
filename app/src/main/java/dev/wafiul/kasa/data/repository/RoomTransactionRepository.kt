package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.dao.CashflowSummary
import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.LoanItem
import dev.wafiul.kasa.domain.model.PendingTriageItem
import dev.wafiul.kasa.domain.model.TriageOutcome
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.TriageAction
import dev.wafiul.kasa.domain.policy.TransactionValidator
import dev.wafiul.kasa.domain.repository.TransactionRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class RoomTransactionRepository @Inject constructor(
    private val db: KasaDatabase,
    private val triageRepository: TriageRepository
) : TransactionRepository {

    override fun observeFiltered(
        type: TransactionType?,
        status: TransactionStatus?,
        accountId: Long?,
        q: String?,
        from: Long,
        to: Long
    ): Flow<List<TransactionEntity>> = db.transactionDao().observeFiltered(type, status, accountId, q, from, to)

    override fun observePending(): Flow<List<TransactionEntity>> = db.transactionDao().observePending()

    override fun observePendingItems(): Flow<List<PendingTriageItem>> = triageRepository.observePendingItems()

    override fun observeMonthlyCashflow(from: Long, to: Long): Flow<CashflowSummary> =
        db.transactionDao().observeMonthlyCashflow(from, to)

    override fun observeAccountBalanceDelta(accountId: Long): Flow<Long> =
        db.transactionDao().observeAccountBalanceDelta(accountId)

    override fun observeOutstanding(type: TransactionType): Flow<Long> =
        db.transactionDao().observeOutstanding(type)

    override suspend fun triage(transactionId: Long, action: TriageAction, saveRule: Boolean): TriageOutcome =
        triageRepository.triage(transactionId, action, saveRule)

    override suspend fun ignorePending(transactionId: Long, now: Long): Boolean =
        db.transactionDao().ignorePending(transactionId, now) > 0

    override suspend fun insertManual(transaction: TransactionEntity): Long {
        val manual = transaction.copy(
            status = TransactionStatus.CONFIRMED,
            sourcePackage = null,
            sourceNotificationKey = null,
            dedupHash = null,
            parserKey = null,
            rawNotificationText = null,
            ruleId = null,
            parentTransactionId = null,
            isSplitParent = false,
            linkedTransactionId = null,
            isSettled = false
        )
        require(TransactionValidator.isValid(manual)) { "Transaksi manual tidak valid" }
        return db.transactionDao().insert(manual)
    }

    override suspend fun findOpenTargets(type: TransactionType): List<LoanItem> =
        db.transactionDao().findOpenDebtOrReceivable(type, null, null).map { tx ->
            val paid = db.transactionDao().sumConfirmedSettlements(tx.id, tx.type)
            LoanItem(transaction = tx, paid = paid, remaining = (tx.amount - paid).coerceAtLeast(0L))
        }

    override fun observeOpenTargets(type: TransactionType): Flow<List<LoanItem>> =
        db.transactionDao().observeOpenDebtOrReceivable(type).flatMapLatest { targets ->
            if (targets.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    targets.map { tx ->
                        db.transactionDao().observeSettlements(tx.id).map { settlements ->
                            val paid = settlements
                                .filter { it.status == TransactionStatus.CONFIRMED && !it.isSplitParent && it.type == tx.type }
                                .sumOf { it.amount }
                            LoanItem(transaction = tx, paid = paid, remaining = (tx.amount - paid).coerceAtLeast(0L))
                        }
                    }
                ) { items -> items.toList() }
            }
        }

    override suspend fun recordSettlement(originalId: Long, amount: Long, accountId: Long, now: Long): Boolean {
        val original = db.transactionDao().findById(originalId)
            ?.takeIf { it.type == TransactionType.DEBT || it.type == TransactionType.RECEIVABLE }
            ?: return false
        val settlement = TransactionEntity(
            type = original.type,
            status = TransactionStatus.CONFIRMED,
            direction = TransactionValidator.expectedDirectionFor(original.type, isSettlement = true),
            amount = amount,
            occurredAt = now,
            createdAt = now,
            updatedAt = now,
            accountId = accountId,
            counterparty = original.counterparty,
            linkedTransactionId = originalId,
            note = "Pelunasan manual"
        )
        return db.transactionDao().insertAutoTransaction(settlement) > 0L
    }
}
