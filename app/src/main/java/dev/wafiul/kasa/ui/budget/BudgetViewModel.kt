package dev.wafiul.kasa.ui.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wafiul.kasa.data.local.dao.BudgetWithCategory
import dev.wafiul.kasa.domain.repository.BudgetRepository
import dev.wafiul.kasa.domain.repository.CategoryRepository
import dev.wafiul.kasa.domain.repository.TransactionRepository
import dev.wafiul.kasa.domain.model.TransactionType
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class BudgetViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val clock: Clock
) : ViewModel() {

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _yearMonth = MutableStateFlow(currentYearMonth())
    val yearMonth: StateFlow<String> = _yearMonth.asStateFlow()

    private val _categories = MutableStateFlow<List<dev.wafiul.kasa.data.local.entity.CategoryEntity>>(emptyList())
    val categories: StateFlow<List<dev.wafiul.kasa.data.local.entity.CategoryEntity>> = _categories.asStateFlow()

    val budgets: StateFlow<List<BudgetWithCategory>> = combine(
        _yearMonth,
        budgetRepository.observeBudgetsByMonth(_yearMonth.value)
    ) { _, budgets -> budgets }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            _categories.value = categoryRepository.observeActive().first()
        }
    }

    private fun currentYearMonth(): String {
        val instant = clock.instant()
        return DateTimeFormatter.ISO_LOCAL_DATE.format(instant.atZone(ZoneId.systemDefault())).take(7)
    }

    fun setYearMonth(value: String) {
        _yearMonth.value = value
    }

    fun nextMonth() {
        val current = _yearMonth.value
        val parts = current.split("-")
        val year = parts[0].toInt()
        val month = parts[1].toInt()
        val next = if (month == 12) "$(year + 1)-01" else "$year-${String.format("%02d", month + 1)}"
        _yearMonth.value = next
    }

    fun previousMonth() {
        val current = _yearMonth.value
        val parts = current.split("-")
        val year = parts[0].toInt()
        val month = parts[1].toInt()
        val prev = if (month == 1) "$(year - 1)-12" else "$year-${String.format("%02d", month - 1)}"
        _yearMonth.value = prev
    }

    fun setBudget(categoryId: Long, amountLimit: Long) {
        if (amountLimit < 0L) {
            _error.value = "Nominal anggaran tidak boleh negatif"
            return
        }
        viewModelScope.launch {
            try {
                val success = budgetRepository.setBudget(categoryId, _yearMonth.value, amountLimit)
                if (!success) {
                    _error.value = "Gagal menyimpan anggaran"
                } else {
                    _error.value = null
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Gagal menyimpan anggaran"
            }
        }
    }

    fun deleteBudget(categoryId: Long) {
        viewModelScope.launch {
            try {
                val success = budgetRepository.deleteBudget(categoryId, _yearMonth.value)
                if (!success) {
                    _error.value = "Gagal menghapus anggaran"
                } else {
                    _error.value = null
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Gagal menghapus anggaran"
            }
        }
    }

    fun getSpent(categoryId: Long): Long {
        // This is called from UI; in production we'd want a Flow, but for simplicity
        // we use a blocking call. Better: expose as Flow.
        throw UnsupportedOperationException("Use observeBudgetsByMonth with spent calculation in UI")
    }

    fun clearError() {
        _error.value = null
    }
}
