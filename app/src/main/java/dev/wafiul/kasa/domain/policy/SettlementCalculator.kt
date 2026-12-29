package dev.wafiul.kasa.domain.policy

import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType

object SettlementCalculator {

    fun expectedDirectionOrNull(type: TransactionType): Direction? = when (type) {
        TransactionType.DEBT -> Direction.OUT
        TransactionType.RECEIVABLE -> Direction.IN
        else -> null
    }

    fun expectedDirection(type: TransactionType): Direction =
        requireNotNull(expectedDirectionOrNull(type)) {
            "Only DEBT and RECEIVABLE support settlement, got $type"
        }

    fun isOpenTarget(original: TransactionEntity?): Boolean {
        if (original == null) return false
        if (original.id == 0L) return false
        if (original.type != TransactionType.DEBT && original.type != TransactionType.RECEIVABLE) return false
        if (original.status != TransactionStatus.CONFIRMED) return false
        if (original.isSettled) return false
        if (original.isSplitParent || original.parentTransactionId != null) return false
        if (original.linkedTransactionId != null) return false
        return true
    }

    fun remainingAmount(original: TransactionEntity, alreadyPaid: Long): Long =
        original.amount - alreadyPaid

    fun canApplyPayment(
        original: TransactionEntity?,
        alreadyPaid: Long,
        paymentAmount: Long,
        paymentType: TransactionType,
        paymentDirection: Direction,
        paymentStatus: TransactionStatus
    ): Boolean {
        if (!isOpenTarget(original) || original == null) return false
        if (paymentType != original.type) return false
        if (paymentStatus != TransactionStatus.CONFIRMED) return false
        if (paymentDirection != expectedDirection(original.type)) return false
        if (paymentAmount <= 0L || alreadyPaid < 0L || alreadyPaid > original.amount) return false
        return paymentAmount <= original.amount - alreadyPaid
    }

    fun isFullySettled(originalAmount: Long, totalSettledAmount: Long): Boolean =
        originalAmount > 0L && totalSettledAmount >= originalAmount
}
