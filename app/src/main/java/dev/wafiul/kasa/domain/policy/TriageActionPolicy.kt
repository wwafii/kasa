package dev.wafiul.kasa.domain.policy

import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.engine.TextNormalizer

enum class TriageAction(val actionId: String, val label: String) {
    CONFIRM_EXPENSE("expense", "Pengeluaran"),
    CONFIRM_INCOME("income", "Pemasukan"),
    CONFIRM_TRANSFER("transfer", "Pindah Saldo"),
    CONFIRM_DEBT("debt", "Hutang"),
    CONFIRM_RECEIVABLE("receivable", "Piutang"),
    SETTLE_DEBT("settle_debt", "Bayar Hutang"),
    SETTLE_RECEIVABLE("settle_receivable", "Lunasin Piutang");

    companion object {
        fun fromActionId(id: String): TriageAction? = entries.firstOrNull { it.actionId == id }
    }
}

data class TriageOption(val action: TriageAction, val label: String)

data class SmartSwapCandidate(
    val originalId: Long,
    val type: TransactionType,
    val counterparty: String?,
    val amount: Long,
    val occurredAt: Long
)

sealed interface TriageRejection {
    data object AlreadyResolved : TriageRejection
    data object AccountRequired : TriageRejection
    data object AmbiguousTransfer : TriageRejection
    data object InvalidSettlement : TriageRejection
    data object InvalidClassification : TriageRejection
}

sealed interface TriageDecision {
    data class Approved(val updated: TransactionEntity, val rule: RuleEntity?) : TriageDecision
    data class Rejected(val reason: TriageRejection) : TriageDecision
}

object TriageActionPolicy {

    fun options(transaction: TransactionEntity, swap: SmartSwapCandidate?): List<TriageOption> {
        val swapAction = when {
            transaction.direction == Direction.OUT && swap?.type == TransactionType.DEBT ->
                TriageAction.SETTLE_DEBT
            transaction.direction == Direction.IN && swap?.type == TransactionType.RECEIVABLE ->
                TriageAction.SETTLE_RECEIVABLE
            else -> null
        }
        return if (transaction.direction == Direction.OUT) {
            listOf(
                TriageOption(TriageAction.CONFIRM_EXPENSE, TriageAction.CONFIRM_EXPENSE.label),
                TriageOption(TriageAction.CONFIRM_TRANSFER, TriageAction.CONFIRM_TRANSFER.label),
                if (swapAction != null) {
                    TriageOption(swapAction, swapAction.label)
                } else {
                    TriageOption(TriageAction.CONFIRM_RECEIVABLE, TriageAction.CONFIRM_RECEIVABLE.label)
                }
            )
        } else {
            listOf(
                TriageOption(TriageAction.CONFIRM_INCOME, TriageAction.CONFIRM_INCOME.label),
                TriageOption(TriageAction.CONFIRM_TRANSFER, TriageAction.CONFIRM_TRANSFER.label),
                if (swapAction != null) {
                    TriageOption(swapAction, swapAction.label)
                } else {
                    TriageOption(TriageAction.CONFIRM_DEBT, TriageAction.CONFIRM_DEBT.label)
                }
            )
        }
    }

    fun selectSmartSwap(
        transaction: TransactionEntity,
        candidates: List<TransactionEntity>
    ): SmartSwapCandidate? {
        val targetType = if (transaction.direction == Direction.OUT) {
            TransactionType.DEBT
        } else {
            TransactionType.RECEIVABLE
        }
        val counterparty = TextNormalizer.normalizeCounterparty(transaction.counterparty)
        val scored = candidates
            .filter { SettlementCalculator.isOpenTarget(it) && it.type == targetType && it.amount >= transaction.amount }
            .map { candidate ->
                val candidateCounterparty = TextNormalizer.normalizeCounterparty(candidate.counterparty)
                val counterpartyMatch = counterparty != null && candidateCounterparty == counterparty
                val amountMatch = candidate.amount == transaction.amount
                val score = (if (counterpartyMatch) 2 else 0) + (if (amountMatch) 1 else 0)
                ScoredSwap(
                    candidate = SmartSwapCandidate(
                        originalId = candidate.id,
                        type = candidate.type,
                        counterparty = candidate.counterparty,
                        amount = candidate.amount,
                        occurredAt = candidate.occurredAt
                    ),
                    score = score
                )
            }
            .filter { it.score > 0 }
            .sortedWith(
                compareByDescending<ScoredSwap> { it.score }
                    .thenByDescending { it.candidate.occurredAt }
                    .thenByDescending { it.candidate.originalId }
            )
            .firstOrNull()
        return scored?.candidate
    }

    fun resolve(
        transaction: TransactionEntity,
        action: TriageAction,
        activeAccounts: List<AccountEntity>,
        swap: SmartSwapCandidate?,
        now: Long,
        saveRule: Boolean = false
    ): TriageDecision {
        if (transaction.status != TransactionStatus.PENDING) {
            return TriageDecision.Rejected(TriageRejection.AlreadyResolved)
        }
        val resolvedAccountId = transaction.accountId
            ?: return TriageDecision.Rejected(TriageRejection.AccountRequired)

        val resolved = when (action) {
            TriageAction.CONFIRM_EXPENSE -> classify(
                transaction = transaction,
                type = TransactionType.EXPENSE,
                direction = Direction.OUT,
                accountId = resolvedAccountId,
                now = now
            )
            TriageAction.CONFIRM_INCOME -> classify(
                transaction = transaction,
                type = TransactionType.INCOME,
                direction = Direction.IN,
                accountId = resolvedAccountId,
                now = now
            )
            TriageAction.CONFIRM_DEBT -> classify(
                transaction = transaction,
                type = TransactionType.DEBT,
                direction = Direction.IN,
                accountId = resolvedAccountId,
                now = now
            )
            TriageAction.CONFIRM_RECEIVABLE -> classify(
                transaction = transaction,
                type = TransactionType.RECEIVABLE,
                direction = Direction.OUT,
                accountId = resolvedAccountId,
                now = now
            )
            TriageAction.CONFIRM_TRANSFER -> resolveTransfer(
                transaction = transaction,
                activeAccounts = activeAccounts,
                resolvedAccountId = resolvedAccountId,
                now = now
            ) ?: return TriageDecision.Rejected(TriageRejection.AmbiguousTransfer)
            TriageAction.SETTLE_DEBT -> resolveSettlement(
                transaction = transaction,
                swap = swap,
                expectedType = TransactionType.DEBT,
                expectedDirection = Direction.OUT,
                accountId = resolvedAccountId,
                now = now
            ) ?: return TriageDecision.Rejected(TriageRejection.InvalidSettlement)
            TriageAction.SETTLE_RECEIVABLE -> resolveSettlement(
                transaction = transaction,
                swap = swap,
                expectedType = TransactionType.RECEIVABLE,
                expectedDirection = Direction.IN,
                accountId = resolvedAccountId,
                now = now
            ) ?: return TriageDecision.Rejected(TriageRejection.InvalidSettlement)
        }

        if (transaction.direction != resolved.direction &&
            action != TriageAction.CONFIRM_TRANSFER
        ) {
            return TriageDecision.Rejected(TriageRejection.InvalidClassification)
        }
        if (!TransactionValidator.isValid(resolved)) {
            return TriageDecision.Rejected(TriageRejection.InvalidClassification)
        }
        val rule = if (saveRule) buildAutoRule(transaction, resolved, now) else null
        return TriageDecision.Approved(updated = resolved, rule = rule)
    }

    private fun classify(
        transaction: TransactionEntity,
        type: TransactionType,
        direction: Direction,
        accountId: Long,
        now: Long
    ): TransactionEntity = transaction.copy(
        type = type,
        status = TransactionStatus.CONFIRMED,
        direction = direction,
        accountId = accountId,
        targetAccountId = null,
        categoryId = transaction.categoryId,
        feeAmount = 0L,
        linkedTransactionId = null,
        updatedAt = now
    )

    private fun resolveTransfer(
        transaction: TransactionEntity,
        activeAccounts: List<AccountEntity>,
        resolvedAccountId: Long,
        now: Long
    ): TransactionEntity? {
        val sourceId: Long
        val targetId: Long
        if (transaction.direction == Direction.OUT) {
            sourceId = resolvedAccountId
            targetId = uniqueOtherAccount(
                activeAccounts = activeAccounts,
                excludedId = sourceId,
                sourcePackage = transaction.sourcePackage,
                allowGlobalFallback = true
            ) ?: return null
        } else {
            targetId = resolvedAccountId
            sourceId = uniqueOtherAccount(
                activeAccounts = activeAccounts,
                excludedId = targetId,
                sourcePackage = transaction.sourcePackage,
                allowGlobalFallback = false
            ) ?: return null
        }
        return transaction.copy(
            type = TransactionType.TRANSFER,
            status = TransactionStatus.CONFIRMED,
            direction = Direction.OUT,
            accountId = sourceId,
            targetAccountId = targetId,
            categoryId = transaction.categoryId,
            feeAmount = transaction.feeAmount,
            linkedTransactionId = null,
            updatedAt = now
        )
    }

    private fun uniqueOtherAccount(
        activeAccounts: List<AccountEntity>,
        excludedId: Long,
        sourcePackage: String?,
        allowGlobalFallback: Boolean
    ): Long? {
        val active = activeAccounts.filter { it.isActive && it.id != excludedId }
        val samePackage = if (sourcePackage != null) {
            active.filter { it.sourcePackage == sourcePackage }
        } else {
            emptyList()
        }
        return when {
            samePackage.size == 1 -> samePackage.single().id
            samePackage.isNotEmpty() -> null
            allowGlobalFallback && active.size == 1 -> active.single().id
            else -> null
        }
    }

    private fun resolveSettlement(
        transaction: TransactionEntity,
        swap: SmartSwapCandidate?,
        expectedType: TransactionType,
        expectedDirection: Direction,
        accountId: Long,
        now: Long
    ): TransactionEntity? {
        if (swap == null || swap.type != expectedType || transaction.direction != expectedDirection) {
            return null
        }
        return transaction.copy(
            type = expectedType,
            status = TransactionStatus.CONFIRMED,
            direction = expectedDirection,
            accountId = accountId,
            targetAccountId = null,
            categoryId = transaction.categoryId,
            feeAmount = 0L,
            linkedTransactionId = swap.originalId,
            updatedAt = now
        )
    }

    private fun buildAutoRule(
        transaction: TransactionEntity,
        updated: TransactionEntity,
        now: Long
    ): RuleEntity? {
        val sourcePackage = transaction.sourcePackage ?: return null
        if (updated.direction != transaction.direction) return null
        val keyword = TextNormalizer.normalizeKeyword(transaction.counterparty)
        val exactAmount = if (keyword == null) transaction.amount else null
        if (keyword == null && exactAmount == null) return null

        return RuleEntity(
            name = "Aturan dari triage",
            isEnabled = true,
            priority = 0,
            matchSourcePackage = sourcePackage,
            matchDirection = transaction.direction,
            matchCounterpartyContains = keyword,
            matchAmountExact = exactAmount,
            assignType = updated.type,
            assignCategoryId = updated.categoryId,
            assignAccountId = updated.accountId,
            assignTargetAccountId = updated.targetAccountId,
            assignStatus = TransactionStatus.CONFIRMED,
            markAsSettlementOf = updated.linkedTransactionId,
            createdAt = now,
            updatedAt = now
        )
    }

    private data class ScoredSwap(val candidate: SmartSwapCandidate, val score: Int)
}
