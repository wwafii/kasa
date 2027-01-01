package dev.wafiul.kasa.ui.debt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.domain.model.LoanItem
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.repository.AccountRepository
import dev.wafiul.kasa.domain.repository.TransactionRepository
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DebtViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    private val clock: Clock
) : ViewModel() {

    private val tab = MutableStateFlow(TransactionType.DEBT)
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val uiState: StateFlow<DebtUiState> = combine(
        tab,
        accountRepository.observeAll()
    ) { selected, accounts -> selected to accounts }.flatMapLatest { (selected, accounts) ->
        combine(
            transactionRepository.observeOutstanding(selected),
            transactionRepository.observeOpenTargets(selected)
        ) { outstanding, items ->
            DebtUiState(
                tab = selected,
                outstanding = outstanding,
                items = items,
                accounts = accounts
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DebtUiState())

    fun setTab(type: TransactionType) {
        tab.value = type
    }

    fun clearError() {
        _error.value = null
    }

    fun recordSettlement(originalId: Long, amount: Long, accountId: Long) {
        if (amount <= 0L || accountId == 0L) {
            _error.value = "Isi nominal pelunasan dan pilih akun"
            return
        }
        viewModelScope.launch {
            val success = transactionRepository.recordSettlement(originalId, amount, accountId, clock.millis())
            _error.value = if (success) null else "Pelunasan melebihi sisa atau tidak valid"
        }
    }
}

data class DebtUiState(
    val tab: TransactionType = TransactionType.DEBT,
    val outstanding: Long = 0L,
    val items: List<LoanItem> = emptyList(),
    val accounts: List<AccountEntity> = emptyList()
)
