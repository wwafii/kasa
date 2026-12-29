package dev.wafiul.kasa.parser.model

sealed interface ParseOutcome {
    data class Success(val data: ParseResult) : ParseOutcome
    data class NotTransaction(val reason: String) : ParseOutcome
    data class Failed(val reason: String, val rawText: String) : ParseOutcome
}
