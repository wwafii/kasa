package dev.wafiul.kasa.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.repository.TransactionRepository
import dev.wafiul.kasa.util.DateTimeUtil
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    clock: Clock
) : ViewModel() {

    private val monthRange = DateTimeUtil.monthRange(clock)

    val uiState: StateFlow<DashboardUiState> = combine(
        transactionRepository.observeMonthlyCashflow(monthRange.first, monthRange.last),
        transactionRepository.observePending(),
        transactionRepository.observeFiltered(null, null, null, null, monthRange.first, monthRange.last)
    ) { cashflow, pending, transactions ->
        DashboardUiState(
            income = cashflow.income,
            expense = cashflow.expense,
            net = cashflow.income - cashflow.expense,
            pendingCount = pending.size,
            recent = transactions.take(RECENT_LIMIT)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    companion object {
        const val RECENT_LIMIT = 8
    }
}

data class DashboardUiState(
    val income: Long = 0L,
    val expense: Long = 0L,
    val net: Long = 0L,
    val pendingCount: Int = 0,
    val recent: List<TransactionEntity> = emptyList()
)
