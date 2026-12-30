package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.TransactionType

interface TriageStore {
    suspend fun findTransactionById(id: Long): TransactionEntity?

    suspend fun findActiveAccounts(): List<AccountEntity>

    suspend fun findOpenDebtOrReceivable(type: TransactionType): List<TransactionEntity>

    suspend fun confirmPendingAndSaveRule(
        id: Long,
        updated: TransactionEntity,
        rule: RuleEntity?
    ): Int
}
