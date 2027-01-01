package dev.wafiul.kasa.engine

import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.SettlementCalculator
import dev.wafiul.kasa.domain.policy.TransactionValidator
import javax.inject.Inject

class RuleEngine @Inject constructor() {

    fun resolveAccount(candidates: List<AccountEntity>, accountHint: String?): Long? {
        val active = candidates.filter { it.isActive }
        if (active.isEmpty()) return null
        if (active.size == 1) return active.first().id

        val hint = TextNormalizer.normalizeAccountHint(accountHint) ?: return null
        return active.filter { TextNormalizer.normalizeAccountHint(it.accountHint) == hint }
            .singleOrNull()
            ?.id
    }

    fun matches(rule: RuleEntity, ctx: RuleContext): Boolean {
        if (!rule.isEnabled) return false

        val hasPackage = !rule.matchSourcePackage.isNullOrBlank()
        val hasDirection = rule.matchDirection != null
        val hasCounterparty = !rule.matchCounterpartyContains.isNullOrBlank()
        val hasAmount = rule.matchAmountExact != null
        if (!hasPackage && !hasDirection && !hasCounterparty && !hasAmount) return false

        if (hasPackage && rule.matchSourcePackage != ctx.sourcePackage) return false
        if (hasDirection && rule.matchDirection != ctx.direction) return false
        if (hasAmount && rule.matchAmountExact != ctx.amount) return false
        if (hasCounterparty) {
            val needle = TextNormalizer.normalizeKeyword(rule.matchCounterpartyContains) ?: return false
            val haystack = TextNormalizer.normalizeCounterparty(ctx.counterparty) ?: return false
            if (!haystack.contains(needle)) return false
        }
        return true
    }

    fun matchingRules(ctx: RuleContext, rules: List<RuleEntity>): List<RuleEntity> =
        rules.filter { matches(it, ctx) }
            .sortedWith(compareByDescending<RuleEntity> { it.priority }.thenBy { it.id })

    suspend fun classify(
        ctx: RuleContext,
        rules: List<RuleEntity>,
        resolvedAccountId: Long?,
        loadAccount: suspend (Long) -> AccountEntity?,
        loadTransaction: suspend (Long) -> TransactionEntity?,
        sumSettlements: suspend (Long, TransactionType) -> Long
    ): Classification {
        for (rule in matchingRules(ctx, rules)) {
            when (rule.assignStatus) {
                TransactionStatus.PENDING -> {
                    val accountId = rule.assignAccountId
                        ?.let { loadAccount(it)?.takeIf { a -> a.isActive }?.id }
                        ?: resolvedAccountId
                    val candidate = Classification(
                        type = rule.assignType,
                        status = TransactionStatus.PENDING,
                        direction = ctx.direction,
                        accountId = accountId,
                        targetAccountId = rule.assignTargetAccountId.takeIf {
                            rule.assignType == TransactionType.TRANSFER &&
                                it != null &&
                                it != accountId &&
                                loadAccount(it)?.isActive == true
                        },
                        categoryId = rule.assignCategoryId,
                        feeAmount = if (rule.assignType == TransactionType.TRANSFER) ctx.feeAmount else 0L,
                        linkedTransactionId = null,
                        ruleId = rule.id
                    )
                    if (isValid(candidate)) return candidate
                }

                TransactionStatus.IGNORED -> {
                    val accountId = rule.assignAccountId
                        ?.let { loadAccount(it)?.takeIf { a -> a.isActive }?.id }
                        ?: resolvedAccountId
                    val candidate = Classification(
                        type = rule.assignType,
                        status = TransactionStatus.IGNORED,
                        direction = ctx.direction,
                        accountId = accountId,
                        targetAccountId = null,
                        categoryId = rule.assignCategoryId,
                        feeAmount = 0L,
                        linkedTransactionId = null,
                        ruleId = rule.id
                    )
                    if (isValid(candidate)) return candidate
                }

                TransactionStatus.DELETED -> continue

                TransactionStatus.CONFIRMED -> {
                    val accountId = if (rule.assignAccountId != null) {
                        loadAccount(rule.assignAccountId)?.takeIf { it.isActive }?.id
                    } else {
                        resolvedAccountId
                    }
                    if (accountId == null || loadAccount(accountId)?.isActive != true) continue

                    val candidate = if (rule.markAsSettlementOf != null) {
                        buildSettlementCandidate(
                            rule = rule,
                            ctx = ctx,
                            accountId = accountId,
                            loadTransaction = loadTransaction,
                            sumSettlements = sumSettlements
                        )
                    } else {
                        val targetId = if (rule.assignType == TransactionType.TRANSFER) {
                            rule.assignTargetAccountId
                        } else {
                            null
                        }
                        if (targetId != null && loadAccount(targetId)?.isActive != true) {
                            null
                        } else {
                            Classification(
                                type = rule.assignType,
                                status = TransactionStatus.CONFIRMED,
                                direction = ctx.direction,
                                accountId = accountId,
                                targetAccountId = targetId,
                                categoryId = rule.assignCategoryId,
                                feeAmount = if (rule.assignType == TransactionType.TRANSFER) ctx.feeAmount else 0L,
                                linkedTransactionId = null,
                                ruleId = rule.id
                            )
                        }
                    }
                    if (candidate != null && isValid(candidate)) return candidate
                }
            }
        }
        return fallbackClassification(ctx.direction, resolvedAccountId)
    }

    fun fallbackClassification(direction: Direction, accountId: Long?): Classification =
        Classification(
            type = if (direction == Direction.OUT) TransactionType.EXPENSE else TransactionType.INCOME,
            status = TransactionStatus.PENDING,
            direction = direction,
            accountId = accountId,
            targetAccountId = null,
            categoryId = null,
            feeAmount = 0L,
            linkedTransactionId = null,
            ruleId = null
        )

    private suspend fun buildSettlementCandidate(
        rule: RuleEntity,
        ctx: RuleContext,
        accountId: Long,
        loadTransaction: suspend (Long) -> TransactionEntity?,
        sumSettlements: suspend (Long, TransactionType) -> Long
    ): Classification? {
        val originalId = rule.markAsSettlementOf ?: return null
        val original = loadTransaction(originalId) ?: return null
        val direction = SettlementCalculator.expectedDirectionOrNull(original.type) ?: return null
        if (direction != ctx.direction) return null
        val alreadyPaid = sumSettlements(originalId, original.type)
        val allowed = SettlementCalculator.canApplyPayment(
            original = original,
            alreadyPaid = alreadyPaid,
            paymentAmount = ctx.amount,
            paymentType = original.type,
            paymentDirection = direction,
            paymentStatus = TransactionStatus.CONFIRMED
        )
        if (!allowed) return null

        return Classification(
            type = original.type,
            status = TransactionStatus.CONFIRMED,
            direction = direction,
            accountId = accountId,
            targetAccountId = null,
            categoryId = rule.assignCategoryId,
            feeAmount = 0L,
            linkedTransactionId = original.id,
            ruleId = rule.id
        )
    }

    private fun isValid(c: Classification): Boolean = TransactionValidator.isValid(
        TransactionEntity(
            type = c.type,
            status = c.status,
            direction = c.direction,
            amount = 1L,
            feeAmount = c.feeAmount,
            occurredAt = 0L,
            createdAt = 0L,
            updatedAt = 0L,
            accountId = c.accountId,
            targetAccountId = c.targetAccountId,
            categoryId = c.categoryId,
            linkedTransactionId = c.linkedTransactionId
        )
    )

    data class RuleContext(
        val sourcePackage: String,
        val direction: Direction,
        val amount: Long,
        val feeAmount: Long = 0L,
        val counterparty: String? = null,
        val accountHint: String? = null
    )

    data class Classification(
        val type: TransactionType,
        val status: TransactionStatus,
        val direction: Direction,
        val accountId: Long?,
        val targetAccountId: Long?,
        val categoryId: Long?,
        val feeAmount: Long,
        val linkedTransactionId: Long?,
        val ruleId: Long?
    )
}
