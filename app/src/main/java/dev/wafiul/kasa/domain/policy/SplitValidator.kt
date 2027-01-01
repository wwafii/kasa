package dev.wafiul.kasa.domain.policy

import dev.wafiul.kasa.data.local.entity.TransactionEntity

object SplitValidator {
    const val PARENT_FLAG_REQUIRED = "split_parent_flag_required"
    const val PARENT_CANNOT_BE_CHILD = "split_parent_cannot_be_child"
    const val PARENT_CANNOT_BE_SETTLEMENT = "split_parent_cannot_be_settlement"
    const val CHILDREN_EMPTY = "split_children_empty"
    const val CHILD_WRONG_PARENT = "split_child_wrong_parent"
    const val CHILD_CANNOT_BE_PARENT = "split_child_cannot_be_parent"
    const val CHILD_CANNOT_SELF_REFERENCE = "split_child_self_reference"
    const val CHILD_AMOUNT_MUST_BE_POSITIVE = "split_child_amount_must_be_positive"
    const val CHILD_CANNOT_BE_SETTLEMENT = "split_child_cannot_be_settlement"
    const val SUM_MISMATCH = "split_sum_mismatch"

    fun validate(parent: TransactionEntity, children: List<TransactionEntity>): List<String> {
        val errors = mutableListOf<String>()

        if (!parent.isSplitParent) errors += PARENT_FLAG_REQUIRED
        if (parent.parentTransactionId != null) errors += PARENT_CANNOT_BE_CHILD
        if (parent.linkedTransactionId != null) errors += PARENT_CANNOT_BE_SETTLEMENT

        if (children.isEmpty()) {
            errors += CHILDREN_EMPTY
        } else {
            var sum = 0L
            var overflowed = false
            for (child in children) {
                if (child.parentTransactionId != parent.id) errors += CHILD_WRONG_PARENT
                if (child.isSplitParent) errors += CHILD_CANNOT_BE_PARENT
                if (parent.id != 0L && child.id == parent.id) errors += CHILD_CANNOT_SELF_REFERENCE
                if (child.amount <= 0L) errors += CHILD_AMOUNT_MUST_BE_POSITIVE
                if (child.linkedTransactionId != null) errors += CHILD_CANNOT_BE_SETTLEMENT
                if (child.amount > Long.MAX_VALUE - sum) {
                    overflowed = true
                } else {
                    sum += child.amount
                }
            }
            if (overflowed || sum != parent.amount) errors += SUM_MISMATCH
        }

        return errors.distinct()
    }

    fun isValid(parent: TransactionEntity, children: List<TransactionEntity>): Boolean =
        validate(parent, children).isEmpty()

    fun requireValid(parent: TransactionEntity, children: List<TransactionEntity>) {
        val errors = validate(parent, children)
        require(errors.isEmpty()) { "Invalid split: ${errors.joinToString(", ")}" }
    }
}
