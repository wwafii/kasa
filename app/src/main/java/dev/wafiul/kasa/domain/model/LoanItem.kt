package dev.wafiul.kasa.domain.model

import dev.wafiul.kasa.data.local.entity.TransactionEntity

data class LoanItem(
    val transaction: TransactionEntity,
    val paid: Long,
    val remaining: Long
)
