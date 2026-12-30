package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.dao.CashflowSummary
import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.PendingTriageItem
import dev.wafiul.kasa.domain.model.TriageOutcome
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.TriageAction
import dev.wafiul.kasa.domain.policy.TransactionValidator
import dev.wafiul.kasa.domain.repository.TransactionRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class RoomTransactionRepository @Inject constructor(
    private val db: KasaDatabase,
    private val triageRepository: TriageRepository
) : TransactionRepository {

    override fun observeFiltered(
        type: TransactionType?,
        status: TransactionStatus?,
        accountId: Long?,
        q: String?,
        from: Long,
        to: Long
    ): Flow<List<TransactionEntity>> = db.transactionDao().observeFiltered(type, status, accountId, q, from, to)

    override fun observePending(): Flow<List<TransactionEntity>> = db.transactionDao().observePending()

    override fun observePendingItems(): Flow<List<PendingTriageItem>> = triageRepository.observePendingItems()

    override fun observeMonthlyCashflow(from: Long, to: Long): Flow<CashflowSummary> =
        db.transactionDao().observeMonthlyCashflow(from, to)

    override fun observeAccountBalanceDelta(accountId: Long): Flow<Long> =
        db.transactionDao().observeAccountBalanceDelta(accountId)

    override fun observeOutstanding(type: TransactionType): Flow<Long> =
        db.transactionDao().observeOutstanding(type)

    override suspend fun triage(transactionId: Long, action: TriageAction, saveRule: Boolean): TriageOutcome =
        triageRepository.triage(transactionId, action, saveRule)

    override suspend fun ignorePending(transactionId: Long, now: Long): Boolean =
        db.transactionDao().ignorePending(transactionId, now) > 0

    override suspend fun insertManual(transaction: TransactionEntity): Long {
        val manual = transaction.copy(
            status = dev.wafiul.kasa.domain.model.TransactionStatus.CONFIRMED,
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
}
