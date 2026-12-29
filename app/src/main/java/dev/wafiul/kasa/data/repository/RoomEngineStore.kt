package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.data.local.entity.UnparsedLogEntity
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.engine.EngineStore
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomEngineStore @Inject constructor(
    private val db: KasaDatabase
) : EngineStore {

    override suspend fun existsByNotificationKey(key: String): Boolean =
        db.transactionDao().existsByNotificationKey(key)

    override suspend fun countDedup(hash: String, from: Long, to: Long): Int =
        db.transactionDao().countDedup(hash, from, to)

    override suspend fun findActiveAccountsBySourcePackage(sourcePackage: String): List<AccountEntity> =
        db.accountDao().findActiveBySourcePackage(sourcePackage)

    override suspend fun findAccountById(id: Long): AccountEntity? =
        db.accountDao().findById(id)

    override suspend fun findEnabledRules(): List<RuleEntity> =
        db.ruleDao().findEnabledByPriority()

    override suspend fun findTransactionById(id: Long): TransactionEntity? =
        db.transactionDao().findById(id)

    override suspend fun sumConfirmedSettlements(originalId: Long, type: TransactionType): Long =
        db.transactionDao().sumConfirmedSettlements(originalId, type)

    override suspend fun existsUnparsedByNotificationKey(key: String): Boolean =
        db.unparsedLogDao().existsByNotificationKey(key)

    override suspend fun insertUnparsedLog(entity: UnparsedLogEntity): Long =
        db.unparsedLogDao().insert(entity)

    override suspend fun insertAutoTransaction(entity: TransactionEntity): Long =
        db.transactionDao().insertAutoTransaction(entity)
}
