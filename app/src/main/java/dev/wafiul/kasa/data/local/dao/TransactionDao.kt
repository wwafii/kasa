package dev.wafiul.kasa.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow

data class CashflowSummary(val income: Long, val expense: Long)

@Dao
interface TransactionDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: TransactionEntity): Long

    @Update
    suspend fun update(entity: TransactionEntity)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun findById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE status = 'PENDING' ORDER BY occurredAt DESC")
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
          AND t.linkedTransactionId IS NULL""")
    fun observeOutstanding(type: TransactionType): Flow<Long>

    @Query("""SELECT * FROM transactions
        WHERE type = :type AND status = 'CONFIRMED' AND isSettled = 0
          AND linkedTransactionId IS NULL
          AND (:counterparty IS NULL OR counterparty = :counterparty)
          AND (:amount IS NULL OR amount = :amount)
        ORDER BY occurredAt DESC""")
    suspend fun findOpenDebtOrReceivable(
        type: TransactionType,
        counterparty: String?,
        amount: Long?
    ): List<TransactionEntity>

    @Query("""UPDATE transactions
        SET rawNotificationText = NULL, updatedAt = :now
        WHERE createdAt < :cutoff AND rawNotificationText IS NOT NULL""")
    suspend fun purgeRawNotificationTextBefore(cutoff: Long, now: Long): Int
}
