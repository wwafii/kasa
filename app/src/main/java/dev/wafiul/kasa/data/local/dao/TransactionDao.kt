package dev.wafiul.kasa.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.SplitPlanner
import dev.wafiul.kasa.domain.policy.SettlementCalculator
import dev.wafiul.kasa.domain.policy.SplitChildInput
import dev.wafiul.kasa.domain.policy.TransactionValidator
import kotlinx.coroutines.flow.Flow

const val ROW_ID_DUPLICATE: Long = -1L
const val ROW_ID_REJECTED_SETTLEMENT: Long = -2L

const val CONFIRM_SUCCESS: Int = 0
const val CONFIRM_NOT_FOUND: Int = -1
const val CONFIRM_ALREADY_RESOLVED: Int = -2
const val CONFIRM_REJECTED_SETTLEMENT: Int = -3
const val CONFIRM_INVALID: Int = -4

const val SPLIT_SUCCESS: Int = 0
const val SPLIT_NOT_FOUND: Int = -1
const val SPLIT_NOT_ELIGIBLE: Int = -2
const val SPLIT_INVALID: Int = -3

data class CashflowSummary(val income: Long, val expense: Long)

data class AccountDelta(
    @ColumnInfo(name = "accountId") val accountId: Long,
    @ColumnInfo(name = "delta") val delta: Long
)

data class SettlementTotal(
    @ColumnInfo(name = "linkedTransactionId") val linkedTransactionId: Long,
    @ColumnInfo(name = "paid") val paid: Long
)

data class LoanWithPaid(
    @Embedded val transaction: TransactionEntity,
    @ColumnInfo(name = "paid") val paid: Long
)

@Dao
interface TransactionDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: TransactionEntity): Long

    @Update
    suspend fun update(entity: TransactionEntity)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun findById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE status = 'PENDING' AND isSplitParent = 0 ORDER BY occurredAt DESC, id DESC")
    fun observePending(): Flow<List<TransactionEntity>>

    @Query("SELECT COUNT(*) FROM transactions WHERE status = 'PENDING' AND isSplitParent = 0")
    fun observePendingCount(): Flow<Int>

    @Query("""SELECT * FROM transactions
        WHERE isSplitParent = 0
          AND (:type IS NULL OR type = :type)
          AND (:status IS NULL OR status = :status)
          AND (:accountId IS NULL OR accountId = :accountId OR targetAccountId = :accountId)
          AND (:q IS NULL OR counterparty LIKE '%' || :q || '%' ESCAPE '\' OR note LIKE '%' || :q || '%' ESCAPE '\')
          AND occurredAt BETWEEN :from AND :to
        ORDER BY occurredAt DESC, id DESC""")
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

    @Query("SELECT * FROM transactions WHERE isSplitParent = 0 ORDER BY occurredAt DESC, id DESC")
    suspend fun getAll(): List<TransactionEntity>

    @Query("DELETE FROM transactions")
    suspend fun deleteAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<TransactionEntity>): List<Long>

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

    /** Satu query agregat untuk semua akun: saldo per akun dari semua transaksi. */
    @Query("""SELECT accountId, SUM(delta) AS delta FROM (
            SELECT accountId AS accountId,
                CASE
                    WHEN type = 'INCOME' OR (type IN ('DEBT', 'RECEIVABLE') AND direction = 'IN') THEN amount
                    WHEN type = 'EXPENSE' OR (type IN ('DEBT', 'RECEIVABLE') AND direction = 'OUT') THEN -amount
                    WHEN type = 'TRANSFER' THEN -(amount + feeAmount)
                    ELSE 0 END AS delta
            FROM transactions
            WHERE status = 'CONFIRMED' AND isSplitParent = 0 AND accountId IS NOT NULL
            UNION ALL
            SELECT targetAccountId AS accountId, amount AS delta
            FROM transactions
            WHERE status = 'CONFIRMED' AND isSplitParent = 0
              AND type = 'TRANSFER' AND targetAccountId IS NOT NULL
        ) GROUP BY accountId""")
    fun observeAccountBalanceDeltas(): Flow<List<AccountDelta>>

    /** Satu query agregat untuk total pelunasan semua record hutang/piutang. */
    @Query("""SELECT linkedTransactionId, SUM(amount) AS paid FROM transactions
        WHERE linkedTransactionId IS NOT NULL
          AND status = 'CONFIRMED' AND isSplitParent = 0
        GROUP BY linkedTransactionId""")
    fun observeSettlementTotals(): Flow<List<SettlementTotal>>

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

    @Query("""SELECT t.*, COALESCE((SELECT SUM(s.amount) FROM transactions s
            WHERE s.linkedTransactionId = t.id AND s.status = 'CONFIRMED'
              AND s.isSplitParent = 0 AND s.type = t.type), 0) AS paid
        FROM transactions t
        WHERE t.type = :type AND t.status = 'CONFIRMED' AND t.isSettled = 0
          AND t.isSplitParent = 0 AND t.linkedTransactionId IS NULL
        ORDER BY t.occurredAt DESC, t.id DESC""")
    suspend fun findOpenDebtOrReceivableWithPaid(type: TransactionType): List<LoanWithPaid>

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

    /** Mengubah status transaksi menjadi DELETED (soft delete). Tidak boleh menghapus split parent. */
    @Query("""UPDATE transactions
        SET status = 'DELETED', updatedAt = :now
        WHERE id = :id
          AND status = 'CONFIRMED'
          AND isSplitParent = 0
          AND parentTransactionId IS NULL
          AND linkedTransactionId IS NULL""")
    suspend fun softDelete(id: Long, now: Long): Int

    /** Memperbarui field transaksi yang boleh diedit. Tidak boleh mengubah split parent/child atau settlement. */
    @Update
    suspend fun updateTransaction(entity: TransactionEntity): Int

    /** Mengecek apakah transaksi bisa diedit (bukan split parent/child, bukan settlement, sudah CONFIRMED). */
    @Query("SELECT COUNT(*) FROM transactions WHERE id = :id AND status = 'CONFIRMED' AND isSplitParent = 0 AND parentTransactionId IS NULL AND linkedTransactionId IS NULL")
    suspend fun isEditable(id: Long): Boolean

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

    /** Atomik: mengubah baris lama jadi wadah split lalu memasukkan semua child leaf. */
    @Transaction
    suspend fun splitTransaction(parentId: Long, inputs: List<SplitChildInput>, now: Long): Int {
        val current = findById(parentId) ?: return SPLIT_NOT_FOUND
        if (current.status != TransactionStatus.CONFIRMED ||
            current.isSplitParent ||
            current.parentTransactionId != null ||
            current.linkedTransactionId != null
        ) {
            return SPLIT_NOT_ELIGIBLE
        }
        val plan = try {
            SplitPlanner.build(current, inputs, now)
        } catch (e: IllegalArgumentException) {
            return SPLIT_INVALID
        }
        update(plan.container)
        plan.children.forEach { insert(it) }
        return SPLIT_SUCCESS
    }
}
