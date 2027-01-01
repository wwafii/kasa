package dev.wafiul.kasa.domain.repository

import dev.wafiul.kasa.data.local.dao.CashflowSummary
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.LoanItem
import dev.wafiul.kasa.domain.model.PendingTriageItem
import dev.wafiul.kasa.domain.model.SplitOutcome
import dev.wafiul.kasa.domain.model.TriageOutcome
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.SplitChildInput
import dev.wafiul.kasa.domain.policy.TriageAction
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {
    fun observeFiltered(
        type: TransactionType?,
        status: TransactionStatus?,
        accountId: Long?,
        q: String?,
        from: Long,
        to: Long
    ): Flow<List<TransactionEntity>>

    fun observePending(): Flow<List<TransactionEntity>>

    fun observePendingCount(): Flow<Int>

    fun observePendingItems(): Flow<List<PendingTriageItem>>

    fun observeMonthlyCashflow(from: Long, to: Long): Flow<CashflowSummary>

    fun observeAccountBalanceDelta(accountId: Long): Flow<Long>

    fun observeOutstanding(type: TransactionType): Flow<Long>

    suspend fun triage(transactionId: Long, action: TriageAction, saveRule: Boolean): TriageOutcome

    suspend fun ignorePending(transactionId: Long, now: Long): Boolean

    suspend fun insertManual(transaction: TransactionEntity): Long

    suspend fun findOpenTargets(type: TransactionType): List<LoanItem>

    fun observeOpenTargets(type: TransactionType): Flow<List<LoanItem>>

    suspend fun recordSettlement(originalId: Long, amount: Long, accountId: Long, now: Long): Boolean

    suspend fun splitTransaction(parentId: Long, inputs: List<SplitChildInput>): SplitOutcome

    /** Memperbarui transaksi yang sudah CONFIRMED. Mengembalikan true jika berhasil. */
    suspend fun updateTransaction(entity: TransactionEntity): Boolean

    /** Soft delete transaksi (set status = DELETED). Mengembalikan true jika berhasil. */
    suspend fun deleteTransaction(id: Long, now: Long): Boolean
}
