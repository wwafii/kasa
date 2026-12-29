package dev.wafiul.kasa.parser.internal

import dev.wafiul.kasa.domain.model.Direction

internal data class ParserProfile(
    val parserKey: String,
    val topUpDirection: Direction,
    val extraNonTransactionRules: List<Pair<Regex, String>> = emptyList(),
    val rejectRules: List<Pair<Regex, String>> = emptyList(),
    val specificDebitPatterns: List<Regex> = emptyList(),
    val specificCreditPatterns: List<Regex> = emptyList(),
    val generalCreditPatterns: List<Regex> = emptyList(),
    val generalDebitPatterns: List<Regex> = emptyList()
)
