package dev.wafiul.kasa.domain.model

import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.policy.TriageRejection

sealed interface TriageOutcome {
    data class Applied(val updated: TransactionEntity, val ruleSaved: Boolean) : TriageOutcome
    data object AlreadyResolved : TriageOutcome
    data object NotFound : TriageOutcome
    data class Rejected(val reason: TriageRejection) : TriageOutcome
    data object Failed : TriageOutcome
}
