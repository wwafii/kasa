package dev.wafiul.kasa.engine

import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.data.local.entity.UnparsedLogEntity
import dev.wafiul.kasa.domain.model.TransactionType

interface EngineStore {
    suspend fun existsByNotificationKey(key: String): Boolean

    suspend fun countDedup(hash: String, from: Long, to: Long): Int

    suspend fun findActiveAccountsBySourcePackage(sourcePackage: String): List<AccountEntity>

    suspend fun findAccountById(id: Long): AccountEntity?

    suspend fun findEnabledRules(): List<RuleEntity>

    suspend fun findTransactionById(id: Long): TransactionEntity?

    suspend fun sumConfirmedSettlements(originalId: Long, type: TransactionType): Long

    suspend fun existsUnparsedByNotificationKey(key: String): Boolean

    suspend fun insertUnparsedLog(entity: UnparsedLogEntity): Long

    suspend fun insertAutoTransaction(entity: TransactionEntity): Long
}
