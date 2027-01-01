package dev.wafiul.kasa.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.SettlementCalculator
import dev.wafiul.kasa.domain.policy.TransactionValidator
import kotlinx.coroutines.flow.Flow

const val ROW_ID_DUPLICATE: Long = -1L
const val ROW_ID_REJECTED_SETTLEMENT: Long = -2L

const val CONFIRM_SUCCESS: Int = 0
const val CONFIRM_NOT_FOUND: Int = -1
const val CONFIRM_ALREADY_RESOLVED: Int = -2
const val CONFIRM_REJECTED_SETTLEMENT: Int = -3
const val CONFIRM_INVALID: Int = -4

data class CashflowSummary(val income: Long, val expense: Long)

@Dao
interface TransactionDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: TransactionEntity): Long

    @Update
    suspend fun update(entity: TransactionEntity)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun findById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE status = 'PENDING' AND isSplitParent = 0 ORDER BY occurredAt DESC")
    fun observePending(): Flow<List<TransactionEntity>>

    @Query("""SELECT * FROM transactions
        WHERE isSplitParent = 0
          AND (:type IS NULL OR type = :type)
          AND (:status IS NULL OR status = :status)
          AND (:accountId IS NULL OR accountId = :accountId OR targetAccountId = :accountId)
          AND (:q IS NULL OR counterparty LIKE '%' || :q || '%' OR note LIKE '%' || :q || '%')
          AND occurredAt BETWEEN :from AND :to
        ORDER BY occurredAt DESC""")
    fun observeFiltered(
        type: TransactionType?,
        status: TransactionStatus?,
        accountId: Long?,
        q: String?,
        from: Long,
        to: Long
    ): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE parentTransactionId = :parentId ORDER BY occurredAt ASC")
    fun observeSplitChildren(parentId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE linkedTransactionId = :originalId ORDER BY occurredAt ASC")
    fun observeSettlements(originalId: Long): Flow<List<TransactionEntity>>

    @Query("""SELECT COUNT(*) FROM transactions
        WHERE dedupHash = :hash AND createdAt BETWEEN :from AND :to""")
    suspend fun countDedup(hash: String, from: Long, to: Long): Int

    @Query("SELECT EXISTS(SELECT 1 FROM transactions WHERE sourceNotificationKey = :key)")
    suspend fun existsByNotificationKey(key: String): Boolean

    @Query("""SELECT
        COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount ELSE 0 END), 0) AS income,
        COALESCE(SUM(CASE
            WHEN type = 'EXPENSE' THEN amount
            WHEN type = 'TRANSFER' THEN feeAmount
            ELSE 0 END), 0) AS expense
        FROM transactions
        WHERE status = 'CONFIRMED' AND isSplitParent = 0
          AND occurredAt BETWEEN :from AND :to""")
    fun observeMonthlyCashflow(from: Long, to: Long): Flow<CashflowSummary>

    @Query("""SELECT
        COALESCE(SUM(CASE
            WHEN type = 'INCOME' THEN amount
            WHEN type = 'DEBT' AND direction = 'IN' THEN amount
            WHEN type = 'RECEIVABLE' AND direction = 'IN' THEN amount
            WHEN type = 'TRANSFER' AND targetAccountId = :accountId THEN amount
            ELSE 0 END), 0) -
        COALESCE(SUM(CASE
            WHEN type = 'EXPENSE' THEN amount
            WHEN type = 'DEBT' AND direction = 'OUT' THEN amount
            WHEN type = 'RECEIVABLE' AND direction = 'OUT' THEN amount
            WHEN type = 'TRANSFER' AND accountId = :accountId THEN amount + feeAmount
            ELSE 0 END), 0)
        FROM transactions
        WHERE status = 'CONFIRMED' AND isSplitParent = 0
          AND (accountId = :accountId OR targetAccountId = :accountId)""")
    fun observeAccountBalanceDelta(accountId: Long): Flow<Long>

    @Query("""SELECT COALESCE(SUM(amount - (
            SELECT COALESCE(SUM(s.amount), 0) FROM transactions s
            WHERE s.linkedTransactionId = t.id AND s.status = 'CONFIRMED'
              AND s.isSplitParent = 0 AND s.type = t.type)), 0)
        FROM transactions t
        WHERE t.type = :type AND t.status = 'CONFIRMED' AND t.isSettled = 0
          AND t.isSplitParent = 0 AND t.linkedTransactionId IS NULL""")
    fun observeOutstanding(type: TransactionType): Flow<Long>

    @Query("""SELECT * FROM transactions
        WHERE type = :type AND status = 'CONFIRMED' AND isSettled = 0
          AND isSplitParent = 0 AND linkedTransactionId IS NULL
          AND (:counterparty IS NULL OR counterparty = :counterparty)
          AND (:amount IS NULL OR amount = :amount)
        ORDER BY occurredAt DESC""")
    suspend fun findOpenDebtOrReceivable(
        type: TransactionType,
        counterparty: String?,
        amount: Long?
    ): List<TransactionEntity>

    @Query("""SELECT * FROM transactions
        WHERE type = :type AND status = 'CONFIRMED' AND isSettled = 0
          AND isSplitParent = 0 AND linkedTransactionId IS NULL
        ORDER BY occurredAt DESC""")
    fun observeOpenDebtOrReceivable(type: TransactionType): Flow<List<TransactionEntity>>

    @Query("""UPDATE transactions
        SET rawNotificationText = NULL, updatedAt = :now
        WHERE createdAt < :cutoff AND rawNotificationText IS NOT NULL""")
    suspend fun purgeRawNotificationTextBefore(cutoff: Long, now: Long): Int

    @Query("""SELECT COALESCE(SUM(s.amount), 0) FROM transactions s
        WHERE s.linkedTransactionId = :originalId
          AND s.status = 'CONFIRMED' AND s.isSplitParent = 0
          AND s.type = :type""")
    suspend fun sumConfirmedSettlements(originalId: Long, type: TransactionType): Long

    @Query("""UPDATE transactions
        SET status = 'IGNORED', updatedAt = :now
        WHERE id = :id AND status = 'PENDING'""")
    suspend fun ignorePending(id: Long, now: Long): Int

    @Query("""UPDATE transactions
        SET isSettled = ((SELECT COALESCE(SUM(s.amount), 0) FROM transactions s
            WHERE s.linkedTransactionId = :originalId
              AND s.status = 'CONFIRMED' AND s.isSplitParent = 0
              AND s.type = transactions.type) >= amount),
            updatedAt = :now
        WHERE id = :originalId""")
    suspend fun refreshSettlementState(originalId: Long, now: Long): Int

    @Transaction
    suspend fun insertAutoTransaction(entity: TransactionEntity): Long {
        val originalId = entity.linkedTransactionId ?: run {
            TransactionValidator.requireValid(entity)
            return insert(entity)
        }
        val original = findById(originalId) ?: return ROW_ID_REJECTED_SETTLEMENT
        val paid = sumConfirmedSettlements(originalId, original.type)
        val allowed = SettlementCalculator.canApplyPayment(
            original = original,
            alreadyPaid = paid,
            paymentAmount = entity.amount,
            paymentType = entity.type,
            paymentDirection = entity.direction,
            paymentStatus = entity.status
        ) && TransactionValidator.isValid(entity)
        if (!allowed) return ROW_ID_REJECTED_SETTLEMENT

        val rowId = insert(entity)
        if (rowId != ROW_ID_DUPLICATE) {
            refreshSettlementState(originalId, entity.updatedAt)
        }
        return rowId
    }

    @Transaction
    suspend fun confirmPending(
        id: Long,
        type: TransactionType,
        direction: Direction,
        accountId: Long,
        targetAccountId: Long?,
        categoryId: Long?,
        feeAmount: Long,
        linkedTransactionId: Long?,
        now: Long
    ): Int {
        val current = findById(id) ?: return CONFIRM_NOT_FOUND
        if (current.status != TransactionStatus.PENDING) return CONFIRM_ALREADY_RESOLVED

        val updated = current.copy(
            type = type,
            status = TransactionStatus.CONFIRMED,
            direction = direction,
            accountId = accountId,
            targetAccountId = targetAccountId,
            categoryId = categoryId,
            feeAmount = feeAmount,
            linkedTransactionId = linkedTransactionId,
            updatedAt = now
        )
        if (!TransactionValidator.isValid(updated)) return CONFIRM_INVALID

        if (linkedTransactionId != null) {
            val original = findById(linkedTransactionId) ?: return CONFIRM_REJECTED_SETTLEMENT
            val paid = sumConfirmedSettlements(linkedTransactionId, original.type)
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

        update(updated)
        if (linkedTransactionId != null) {
            refreshSettlementState(linkedTransactionId, now)
        }
        return CONFIRM_SUCCESS
    }
}
