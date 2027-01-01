package dev.wafiul.kasa.domain.model

sealed interface SplitOutcome {
    data object Success : SplitOutcome
    data object NotFound : SplitOutcome
    data object NotEligible : SplitOutcome
    data object Invalid : SplitOutcome
}
