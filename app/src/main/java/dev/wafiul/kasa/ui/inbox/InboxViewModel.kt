package dev.wafiul.kasa.ui.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wafiul.kasa.domain.model.PendingTriageItem
import dev.wafiul.kasa.domain.model.TriageOutcome
import dev.wafiul.kasa.domain.policy.TriageAction
import dev.wafiul.kasa.domain.policy.TriageRejection
import dev.wafiul.kasa.domain.repository.TransactionRepository
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class InboxViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val clock: Clock
) : ViewModel() {

    private val _saveRule = MutableStateFlow(false)
    val saveRule: StateFlow<Boolean> = _saveRule.asStateFlow()

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val message: SharedFlow<String> = _message.asSharedFlow()

    val items: StateFlow<List<PendingTriageItem>> = transactionRepository.observePendingItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setSaveRule(enabled: Boolean) {
        _saveRule.value = enabled
    }

    fun act(transactionId: Long, action: TriageAction) {
        viewModelScope.launch {
            when (val outcome = transactionRepository.triage(transactionId, action, _saveRule.value)) {
                is TriageOutcome.Rejected -> _message.emit(rejectionMessage(outcome.reason))
                TriageOutcome.Failed -> _message.emit("Gagal memproses transaksi, coba lagi")
                is TriageOutcome.Applied,
                TriageOutcome.AlreadyResolved,
                TriageOutcome.NotFound -> Unit
            }
        }
    }

    fun ignore(transactionId: Long) {
        viewModelScope.launch {
            transactionRepository.ignorePending(transactionId, clock.millis())
        }
    }

    private fun rejectionMessage(reason: TriageRejection): String = when (reason) {
        TriageRejection.AmbiguousTransfer -> "Pilih akun lain pada layar transaksi"
        TriageRejection.InvalidSettlement -> "Pelunasan melebihi sisa atau tidak cocok"
        TriageRejection.AccountRequired -> "Akun belum diketahui, atur secara manual"
        TriageRejection.AlreadyResolved -> "Transaksi sudah dikonfirmasi"
        TriageRejection.InvalidClassification -> "Klasifikasi tidak valid"
    }
}
