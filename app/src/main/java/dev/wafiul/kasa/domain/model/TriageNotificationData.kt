package dev.wafiul.kasa.domain.model

import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.policy.TriageOption

data class TriageNotificationData(
    val transactionId: Long,
    val amount: Long,
    val counterparty: String?,
    val direction: Direction,
    val options: List<TriageOption>
)

data class PendingTriageItem(
    val transaction: TransactionEntity,
    val options: List<TriageOption>
)
