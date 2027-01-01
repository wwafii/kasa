package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow

interface TriageStore {
    fun observePending(): Flow<List<TransactionEntity>>

    suspend fun findTransactionById(id: Long): TransactionEntity?

    suspend fun findActiveAccounts(): List<AccountEntity>

    suspend fun findOpenDebtOrReceivable(type: TransactionType): List<TransactionEntity>

    fun observeOpenDebtOrReceivable(type: TransactionType): Flow<List<TransactionEntity>>

    suspend fun confirmPendingAndSaveRule(
        id: Long,
        updated: TransactionEntity,
        rule: RuleEntity?
    ): Int
}
