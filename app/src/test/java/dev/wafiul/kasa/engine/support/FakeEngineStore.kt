package dev.wafiul.kasa.engine.support

import dev.wafiul.kasa.data.local.dao.ROW_ID_DUPLICATE
import dev.wafiul.kasa.data.local.dao.ROW_ID_REJECTED_SETTLEMENT
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.data.local.entity.UnparsedLogEntity
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.SettlementCalculator
import dev.wafiul.kasa.domain.policy.TransactionValidator
import dev.wafiul.kasa.engine.EngineStore
import kotlinx.coroutines.delay

class FakeEngineStore : EngineStore {
    val accounts = mutableListOf<AccountEntity>()
    val rules = mutableListOf<RuleEntity>()
    val transactions = mutableListOf<TransactionEntity>()
    val unparsedLogs = mutableListOf<UnparsedLogEntity>()

    private var nextTxId = 1L
    private var nextLogId = 1L

    var insertDelayMillis: Long = 0L
    var forceConflictOnNextInsert: Boolean = false
    var forceRejectSettlementOnNextInsert: Boolean = false
    var throwOnInsert: Exception? = null

    var unparsedInsertCount = 0
        private set
    var txInsertAttempts = 0
        private set

    override suspend fun existsByNotificationKey(key: String): Boolean {
        if (insertDelayMillis > 0) delay(insertDelayMillis)
        return transactions.any { it.sourceNotificationKey == key }
    }

    override suspend fun countDedup(hash: String, from: Long, to: Long): Int {
        if (insertDelayMillis > 0) delay(insertDelayMillis)
        return transactions.count { it.dedupHash == hash && it.createdAt in from..to }
    }

    override suspend fun findActiveAccountsBySourcePackage(sourcePackage: String): List<AccountEntity> =
        accounts.filter { it.isActive && it.sourcePackage == sourcePackage }.sortedBy { it.id }

    override suspend fun findAccountById(id: Long): AccountEntity? =
        accounts.firstOrNull { it.id == id }

    override suspend fun findEnabledRules(): List<RuleEntity> =
        rules.filter { it.isEnabled }
            .sortedWith(compareByDescending<RuleEntity> { it.priority }.thenBy { it.id })

    override suspend fun findTransactionById(id: Long): TransactionEntity? =
        transactions.firstOrNull { it.id == id }?.copy()

    override suspend fun sumConfirmedSettlements(originalId: Long, type: TransactionType): Long =
        transactions.filter {
            it.linkedTransactionId == originalId &&
                it.status == TransactionStatus.CONFIRMED &&
                !it.isSplitParent &&
                it.type == type
        }.sumOf { it.amount }

    override suspend fun existsUnparsedByNotificationKey(key: String): Boolean =
        unparsedLogs.any { it.sourceNotificationKey == key }

    override suspend fun insertUnparsedLog(entity: UnparsedLogEntity): Long {
        unparsedInsertCount++
        val key = entity.sourceNotificationKey
        if (key != null && unparsedLogs.any { it.sourceNotificationKey == key }) {
            return ROW_ID_DUPLICATE
        }
        val id = nextLogId++
        unparsedLogs.add(entity.copy(id = id))
        return id
    }

    override suspend fun insertAutoTransaction(entity: TransactionEntity): Long {
        txInsertAttempts++
        throwOnInsert?.let { throw it }

        if (forceRejectSettlementOnNextInsert && entity.linkedTransactionId != null) {
            forceRejectSettlementOnNextInsert = false
            return ROW_ID_REJECTED_SETTLEMENT
        }

        if (entity.linkedTransactionId != null) {
            val originalId = entity.linkedTransactionId
            val original = findTransactionById(originalId)
            val paid = sumConfirmedSettlements(originalId, original?.type ?: entity.type)
            val allowed = original != null && SettlementCalculator.canApplyPayment(
                original = original,
                alreadyPaid = paid,
                paymentAmount = entity.amount,
                paymentType = entity.type,
                paymentDirection = entity.direction,
                paymentStatus = entity.status
            ) && TransactionValidator.isValid(entity)
            if (!allowed) return ROW_ID_REJECTED_SETTLEMENT
        }

        if (insertDelayMillis > 0) delay(insertDelayMillis)

        if (forceConflictOnNextInsert) {
            forceConflictOnNextInsert = false
            return ROW_ID_DUPLICATE
        }

        val key = entity.sourceNotificationKey
        if (key != null && transactions.any { it.sourceNotificationKey == key }) {
            return ROW_ID_DUPLICATE
        }

        while (transactions.any { it.id == nextTxId }) nextTxId++
        val id = nextTxId++
        val stored = entity.copy(id = id)
        transactions.add(stored)

        stored.linkedTransactionId?.let { originalId ->
            val original = transactions.first { it.id == originalId }
            val totalPaid = sumConfirmedSettlements(originalId, original.type)
            val settled = SettlementCalculator.isFullySettled(original.amount, totalPaid)
            val index = transactions.indexOfFirst { it.id == originalId }
            transactions[index] = original.copy(isSettled = settled)
        }

        return id
    }
}
