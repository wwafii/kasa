package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.dao.CONFIRM_ALREADY_RESOLVED
import dev.wafiul.kasa.data.local.dao.CONFIRM_INVALID
import dev.wafiul.kasa.data.local.dao.CONFIRM_NOT_FOUND
import dev.wafiul.kasa.data.local.dao.CONFIRM_REJECTED_SETTLEMENT
import dev.wafiul.kasa.data.local.dao.CONFIRM_SUCCESS
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.PendingTriageItem
import dev.wafiul.kasa.domain.model.TriageNotificationData
import dev.wafiul.kasa.domain.model.TriageOutcome
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.TriageAction
import dev.wafiul.kasa.domain.policy.TriageActionPolicy
import dev.wafiul.kasa.domain.policy.TriageDecision
import dev.wafiul.kasa.domain.policy.TriageRejection
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class TriageRepository @Inject constructor(
    private val store: TriageStore,
    private val clock: Clock
) {
    private val mutex = Mutex()

    fun observePendingItems(): Flow<List<PendingTriageItem>> = combine(
        store.observePending(),
        store.observeOpenDebtOrReceivable(TransactionType.DEBT),
        store.observeOpenDebtOrReceivable(TransactionType.RECEIVABLE)
    ) { rows, debts, receivables ->
        rows.map { tx ->
            val candidates = if (tx.direction == Direction.OUT) debts else receivables
            val swap = TriageActionPolicy.selectSmartSwap(tx, candidates)
            PendingTriageItem(transaction = tx, options = TriageActionPolicy.options(tx, swap))
        }
    }

    suspend fun buildNotification(transactionId: Long): TriageNotificationData? = mutex.withLock {
        val tx = store.findTransactionById(transactionId)?.takeIf { it.status == TransactionStatus.PENDING }
            ?: return@withLock null
        val swap = TriageActionPolicy.selectSmartSwap(tx, store.findOpenDebtOrReceivable(targetTypeFor(tx.direction)))
        TriageNotificationData(
            transactionId = tx.id,
            amount = tx.amount,
            counterparty = tx.counterparty,
            direction = tx.direction,
            options = TriageActionPolicy.options(tx, swap)
        )
    }

    suspend fun triage(
        transactionId: Long,
        action: TriageAction,
        saveRule: Boolean = false
    ): TriageOutcome = mutex.withLock {
        try {
            val tx = store.findTransactionById(transactionId) ?: return@withLock TriageOutcome.NotFound
            if (tx.status != TransactionStatus.PENDING) return@withLock TriageOutcome.AlreadyResolved

            val swap = TriageActionPolicy.selectSmartSwap(tx, store.findOpenDebtOrReceivable(targetTypeFor(tx.direction)))
            when (val decision = TriageActionPolicy.resolve(
                transaction = tx,
                action = action,
                activeAccounts = store.findActiveAccounts(),
                swap = swap,
                now = clock.millis(),
                saveRule = saveRule
            )) {
                is TriageDecision.Rejected -> TriageOutcome.Rejected(decision.reason)
                is TriageDecision.Approved -> apply(decision)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TriageOutcome.Failed
        }
    }

    private suspend fun apply(decision: TriageDecision.Approved): TriageOutcome =
        when (
            val result = store.confirmPendingAndSaveRule(
                id = decision.updated.id,
                updated = decision.updated,
                rule = decision.rule
            )
        ) {
            CONFIRM_SUCCESS -> TriageOutcome.Applied(decision.updated, decision.rule != null)
            CONFIRM_ALREADY_RESOLVED -> TriageOutcome.AlreadyResolved
            CONFIRM_NOT_FOUND -> TriageOutcome.NotFound
            CONFIRM_REJECTED_SETTLEMENT -> TriageOutcome.Rejected(TriageRejection.InvalidSettlement)
            CONFIRM_INVALID -> TriageOutcome.Rejected(TriageRejection.InvalidClassification)
            else -> TriageOutcome.Failed
        }

    private fun targetTypeFor(direction: Direction): TransactionType =
        if (direction == Direction.OUT) TransactionType.DEBT else TransactionType.RECEIVABLE
}
