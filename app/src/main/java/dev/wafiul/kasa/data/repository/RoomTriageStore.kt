package dev.wafiul.kasa.data.repository

import androidx.room.withTransaction
import dev.wafiul.kasa.data.local.dao.CONFIRM_SUCCESS
import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.TransactionType
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class RoomTriageStore @Inject constructor(
    private val db: KasaDatabase
) : TriageStore {

    override fun observePending(): Flow<List<TransactionEntity>> = db.transactionDao().observePending()

    override suspend fun findTransactionById(id: Long): TransactionEntity? =
        db.transactionDao().findById(id)

    override suspend fun findActiveAccounts(): List<AccountEntity> =
        db.accountDao().findAllActive()

    override suspend fun findOpenDebtOrReceivable(type: TransactionType): List<TransactionEntity> =
        db.transactionDao().findOpenDebtOrReceivable(type, null, null)

    override fun observeOpenDebtOrReceivable(type: TransactionType): Flow<List<TransactionEntity>> =
        db.transactionDao().observeOpenDebtOrReceivable(type)

    override suspend fun confirmPendingAndSaveRule(
        id: Long,
        updated: TransactionEntity,
        rule: RuleEntity?
    ): Int = db.withTransaction {
        val result = db.transactionDao().confirmPending(
            id = id,
            type = updated.type,
            direction = updated.direction,
            accountId = requireNotNull(updated.accountId),
            targetAccountId = updated.targetAccountId,
            categoryId = updated.categoryId,
            feeAmount = updated.feeAmount,
            linkedTransactionId = updated.linkedTransactionId,
            now = updated.updatedAt
        )
        if (result == CONFIRM_SUCCESS && rule != null) {
            db.ruleDao().insert(rule)
        }
        result
    }
}
