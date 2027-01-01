package dev.wafiul.kasa.ui.triage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wafiul.kasa.domain.model.PendingTriageItem
import dev.wafiul.kasa.domain.model.TriageOutcome
import dev.wafiul.kasa.domain.policy.TriageAction
import dev.wafiul.kasa.domain.policy.TriageRejection
import dev.wafiul.kasa.data.repository.TriageRepository
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface TriageSheetStatus {
    data object Idle : TriageSheetStatus
    data object Working : TriageSheetStatus
    data object Applied : TriageSheetStatus
    data class Rejected(val reason: TriageRejection) : TriageSheetStatus
    data object Failed : TriageSheetStatus
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TriageBottomSheetViewModel @Inject constructor(
    private val triageRepository: TriageRepository
) : ViewModel() {

    private val transactionId = MutableStateFlow(-1L)

    val item: StateFlow<PendingTriageItem?> = transactionId
        .flatMapLatest { id ->
            triageRepository.observePendingItems().map { rows ->
                rows.firstOrNull { it.transaction.id == id }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _saveRule = MutableStateFlow(false)
    val saveRule: StateFlow<Boolean> = _saveRule.asStateFlow()

    private val _status = MutableStateFlow<TriageSheetStatus>(TriageSheetStatus.Idle)
    val status: StateFlow<TriageSheetStatus> = _status.asStateFlow()

    fun bind(transactionId: Long) {
        this.transactionId.value = transactionId
    }

    fun setSaveRule(enabled: Boolean) {
        _saveRule.value = enabled
    }

    fun confirm(action: TriageAction) {
        val id = transactionId.value
        if (id <= 0L || _status.value == TriageSheetStatus.Working) return
        _status.value = TriageSheetStatus.Working
        viewModelScope.launch {
            _status.value = when (val outcome = triageRepository.triage(id, action, _saveRule.value)) {
                is TriageOutcome.Applied -> TriageSheetStatus.Applied
                TriageOutcome.AlreadyResolved -> TriageSheetStatus.Applied
                is TriageOutcome.Rejected -> TriageSheetStatus.Rejected(outcome.reason)
                TriageOutcome.NotFound -> TriageSheetStatus.Failed
                TriageOutcome.Failed -> TriageSheetStatus.Failed
            }
        }
    }
}
