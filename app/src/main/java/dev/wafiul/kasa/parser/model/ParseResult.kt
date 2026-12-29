package dev.wafiul.kasa.parser.model

import dev.wafiul.kasa.domain.model.Direction

data class ParseResult(
    val amount: Long,
    val direction: Direction,
    val counterparty: String? = null,
    val accountHint: String? = null,
    val occurredAt: Long? = null,
    val feeAmount: Long = 0L,
    val parserKey: String,
    val rawText: String
) {
    init {
        require(amount > 0L) { "amount must be > 0, was $amount" }
        require(feeAmount >= 0L) { "feeAmount must be >= 0, was $feeAmount" }
    }
}
