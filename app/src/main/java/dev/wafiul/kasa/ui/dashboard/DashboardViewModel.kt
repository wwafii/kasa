package dev.wafiul.kasa.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.repository.TransactionRepository
import dev.wafiul.kasa.util.DateTimeUtil
import java.time.Clock
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val clock: Clock
) : ViewModel() {

    private val _currentMonth = MutableStateFlow(DateTimeUtil.currentYearMonth(clock))
    val currentMonth: StateFlow<YearMonth> = _currentMonth.asStateFlow()

    private val monthRange = _currentMonth
        .map { DateTimeUtil.monthRange(it) }
        .distinctUntilChanged()

    val uiState: StateFlow<DashboardUiState> = monthRange.flatMapLatest { range ->
        combine(
            transactionRepository.observeMonthlyCashflow(range.first, range.last),
            transactionRepository.observePending(),
            transactionRepository.observeFiltered(null, null, null, null, range.first, range.last)
        ) { cashflow, pending, transactions ->
            DashboardUiState(
                income = cashflow.income,
                expense = cashflow.expense,
                net = cashflow.income - cashflow.expense,
                pendingCount = pending.size,
                recent = transactions.take(RECENT_LIMIT)
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    /** Dipanggil saat resume dan saat melewati batas bulan agar query tidak memakai bulan lama. */
    fun refreshCurrentMonth() {
        _currentMonth.value = DateTimeUtil.currentYearMonth(clock)
    }

    fun millisUntilNextMonthBoundary(): Long = DateTimeUtil.millisUntilNextMonth(clock)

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
