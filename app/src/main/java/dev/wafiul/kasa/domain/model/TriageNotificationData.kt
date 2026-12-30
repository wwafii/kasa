package dev.wafiul.kasa.domain.model

import dev.wafiul.kasa.domain.policy.TriageOption

data class TriageNotificationData(
    val transactionId: Long,
    val amount: Long,
    val counterparty: String?,
    val direction: Direction,
    val options: List<TriageOption>
)
