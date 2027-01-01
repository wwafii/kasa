package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.dao.CashflowSummary
import dev.wafiul.kasa.data.local.dao.SPLIT_INVALID
import dev.wafiul.kasa.data.local.dao.SPLIT_NOT_ELIGIBLE
import dev.wafiul.kasa.data.local.dao.SPLIT_NOT_FOUND
import dev.wafiul.kasa.data.local.dao.SPLIT_SUCCESS
import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.LoanItem
import dev.wafiul.kasa.domain.model.PendingTriageItem
import dev.wafiul.kasa.domain.model.SplitOutcome
import dev.wafiul.kasa.domain.model.TriageOutcome
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.SplitChildInput
import dev.wafiul.kasa.domain.policy.TriageAction
import java.time.Clock
import dev.wafiul.kasa.domain.policy.TransactionValidator
import dev.wafiul.kasa.domain.repository.TransactionRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

@Singleton
class RoomTransactionRepository @Inject constructor(
    private val db: KasaDatabase,
    private val triageRepository: TriageRepository,
    private val clock: Clock
) : TransactionRepository {

    override fun observeFiltered(
        type: TransactionType?,
        status: TransactionStatus?,
        accountId: Long?,
        q: String?,
        from: Long,
        to: Long
    ): Flow<List<TransactionEntity>> = db.transactionDao().observeFiltered(
        type = type,
        status = status,
        accountId = accountId,
        q = q?.replace("\\", "\\\\")?.replace("%", "\\%")?.replace("_", "\\_"),
        from = from,
        to = to
    )

    override fun observePending(): Flow<List<TransactionEntity>> = db.transactionDao().observePending()

    override fun observePendingCount(): Flow<Int> = db.transactionDao().observePendingCount()

    override fun observePendingItems(): Flow<List<PendingTriageItem>> = triageRepository.observePendingItems()

    override fun observeMonthlyCashflow(from: Long, to: Long): Flow<CashflowSummary> =
        db.transactionDao().observeMonthlyCashflow(from, to)

    override fun observeAccountBalanceDelta(accountId: Long): Flow<Long> =
        db.transactionDao().observeAccountBalanceDeltas().map { deltas ->
            deltas.firstOrNull { ad -> ad.accountId == accountId }?.delta ?: 0L
        }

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
        db.transactionDao().findOpenDebtOrReceivableWithPaid(type).map { row ->
            LoanItem(
                transaction = row.transaction,
                paid = row.paid,
                remaining = (row.transaction.amount - row.paid).coerceAtLeast(0L)
            )
        }

    override fun observeOpenTargets(type: TransactionType): Flow<List<LoanItem>> =
        combine(
            db.transactionDao().observeOpenDebtOrReceivable(type),
            db.transactionDao().observeSettlementTotals()
        ) { targets, totals ->
            val paidById = totals.associateBy { it.linkedTransactionId }
            targets.map { tx ->
                val paid = paidById[tx.id]?.paid ?: 0L
                LoanItem(transaction = tx, paid = paid, remaining = (tx.amount - paid).coerceAtLeast(0L))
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

    override suspend fun splitTransaction(parentId: Long, inputs: List<SplitChildInput>): SplitOutcome =
        when (db.transactionDao().splitTransaction(parentId, inputs, clock.millis())) {
            SPLIT_SUCCESS -> SplitOutcome.Success
            SPLIT_NOT_FOUND -> SplitOutcome.NotFound
            SPLIT_NOT_ELIGIBLE -> SplitOutcome.NotEligible
            SPLIT_INVALID -> SplitOutcome.Invalid
            else -> SplitOutcome.Invalid
        }

    override suspend fun updateTransaction(entity: TransactionEntity): Boolean {
        // Tidak boleh mengubah split parent, split child, atau settlement
        if (entity.isSplitParent || entity.parentTransactionId != null || entity.linkedTransactionId != null) {
            return false
        }
        // Tidak boleh mengubah status ke non-CONFIRMED melalui updateTransaction
        val updated = entity.copy(status = TransactionStatus.CONFIRMED)
        val errors = TransactionValidator.validate(updated)
        if (errors.isNotEmpty()) {
            return false
        }
        val rows = db.transactionDao().updateTransaction(updated)
        return rows > 0
    }

    override suspend fun deleteTransaction(id: Long, now: Long): Boolean {
        // Soft delete: hanya transaksi CONFIRMED yang bukan split parent/child dan bukan settlement
        val rows = db.transactionDao().softDelete(id, now)
        return rows > 0
    }
}
