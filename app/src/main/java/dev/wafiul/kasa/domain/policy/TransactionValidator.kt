package dev.wafiul.kasa.domain.policy

import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType

object TransactionValidator {
    const val AMOUNT_MUST_BE_POSITIVE = "amount_must_be_positive"
    const val FEE_MUST_BE_NON_NEGATIVE = "fee_must_be_non_negative"
    const val FEE_ONLY_ON_TRANSFER = "fee_only_on_transfer"
    const val ACCOUNT_REQUIRED_FOR_CONFIRMED = "account_required_for_confirmed"
    const val TRANSFER_TARGET_REQUIRED = "transfer_target_required"
    const val TRANSFER_TARGET_MUST_DIFFER = "transfer_target_must_differ"
    const val TARGET_ONLY_FOR_TRANSFER = "target_only_for_transfer"
    const val DIRECTION_MISMATCH_FOR_TYPE = "direction_mismatch_for_type"
    const val LINKED_ONLY_FOR_DEBT_OR_RECEIVABLE = "linked_only_for_debt_or_receivable"
    const val SETTLEMENT_MUST_BE_CONFIRMED = "settlement_must_be_confirmed"
    const val SELF_LINK_NOT_ALLOWED = "self_link_not_allowed"
    const val SPLIT_CHILD_CANNOT_BE_SPLIT_PARENT = "split_child_cannot_be_split_parent"
    const val SPLIT_CHILD_CANNOT_BE_SETTLEMENT = "split_child_cannot_be_settlement"

    fun validate(entity: TransactionEntity): List<String> {
        val errors = mutableListOf<String>()

        if (entity.amount <= 0L) errors += AMOUNT_MUST_BE_POSITIVE
        if (entity.feeAmount < 0L) errors += FEE_MUST_BE_NON_NEGATIVE

        if (entity.parentTransactionId != null) {
            if (entity.isSplitParent) errors += SPLIT_CHILD_CANNOT_BE_SPLIT_PARENT
            if (entity.linkedTransactionId != null) errors += SPLIT_CHILD_CANNOT_BE_SETTLEMENT
        }

        if (entity.linkedTransactionId != null) {
            if (entity.type != TransactionType.DEBT && entity.type != TransactionType.RECEIVABLE) {
                errors += LINKED_ONLY_FOR_DEBT_OR_RECEIVABLE
            }
            if (entity.status != TransactionStatus.CONFIRMED) {
                errors += SETTLEMENT_MUST_BE_CONFIRMED
            }
            if (entity.id != 0L && entity.id == entity.linkedTransactionId) {
                errors += SELF_LINK_NOT_ALLOWED
            }
        }

        if (entity.status == TransactionStatus.CONFIRMED) {
            if (entity.accountId == null) {
                errors += ACCOUNT_REQUIRED_FOR_CONFIRMED
            }

            if (entity.type == TransactionType.TRANSFER) {
                if (entity.targetAccountId == null) {
                    errors += TRANSFER_TARGET_REQUIRED
                } else if (entity.targetAccountId == entity.accountId) {
                    errors += TRANSFER_TARGET_MUST_DIFFER
                }
            } else {
                if (entity.targetAccountId != null) errors += TARGET_ONLY_FOR_TRANSFER
                if (entity.feeAmount != 0L) errors += FEE_ONLY_ON_TRANSFER
            }

            val expectedDirection = expectedDirectionFor(
                type = entity.type,
                isSettlement = entity.linkedTransactionId != null
            )
            if (entity.direction != expectedDirection) {
                errors += DIRECTION_MISMATCH_FOR_TYPE
            }
        }

        return errors
    }

    fun isValid(entity: TransactionEntity): Boolean = validate(entity).isEmpty()

    fun requireValid(entity: TransactionEntity) {
        val errors = validate(entity)
        require(errors.isEmpty()) { "Invalid transaction: ${errors.joinToString(", ")}" }
    }

    fun expectedDirectionFor(type: TransactionType, isSettlement: Boolean): Direction = when (type) {
        TransactionType.EXPENSE -> Direction.OUT
        TransactionType.INCOME -> Direction.IN
        TransactionType.TRANSFER -> Direction.OUT
        TransactionType.DEBT -> if (isSettlement) Direction.OUT else Direction.IN
        TransactionType.RECEIVABLE -> if (isSettlement) Direction.IN else Direction.OUT
    }
}
