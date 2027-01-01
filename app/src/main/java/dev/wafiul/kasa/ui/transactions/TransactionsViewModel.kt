package dev.wafiul.kasa.ui.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.CategoryEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.model.SplitOutcome
import dev.wafiul.kasa.domain.policy.SplitChildInput
import dev.wafiul.kasa.domain.policy.TransactionValidator
import dev.wafiul.kasa.domain.repository.AccountRepository
import dev.wafiul.kasa.domain.repository.CategoryRepository
import dev.wafiul.kasa.domain.repository.TransactionRepository
import dev.wafiul.kasa.util.DateTimeUtil
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ManualTransactionInput(
    val type: TransactionType = TransactionType.EXPENSE,
    val amount: Long = 0L,
    val feeAmount: Long = 0L,
    val accountId: Long? = null,
    val targetAccountId: Long? = null,
    val categoryId: Long? = null,
    val counterparty: String? = null,
    val note: String? = null
)

data class TransactionsUiState(
    val transactions: List<TransactionEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val typeFilter: TransactionType? = null,
    val accountFilter: Long? = null,
    val query: String = "",
    val monthOffset: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    private val clock: Clock
) : ViewModel() {

    private val typeFilter = MutableStateFlow<TransactionType?>(null)
    private val accountFilter = MutableStateFlow<Long?>(null)
    private val query = MutableStateFlow<String?>(null)
    private val monthOffset = MutableStateFlow(0)
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _splitCompleted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val splitCompleted: SharedFlow<Unit> = _splitCompleted.asSharedFlow()

    private val criteria: StateFlow<FilterCriteria> = combine(
        typeFilter,
        accountFilter,
        query,
        monthOffset
    ) { type, account, q, offset ->
        FilterCriteria(type, account, q?.trim()?.takeIf { it.isNotEmpty() }, offset)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FilterCriteria(null, null, null, 0))

    private val rows = criteria.flatMapLatest { filter ->
        val range = DateTimeUtil.monthRange(clock, offsetMonths = filter.monthOffset)
        transactionRepository.observeFiltered(
            type = filter.type,
            status = null,
            accountId = filter.account,
            q = filter.query,
            from = range.first,
            to = range.last
        )
    }

    val uiState: StateFlow<TransactionsUiState> = combine(
        rows,
        combine(accountRepository.observeAll(), categoryRepository.observeActive()) { accounts, categories ->
            accounts to categories
        },
        criteria
    ) { transactions, (accounts, categories), filter ->
        TransactionsUiState(
            transactions = transactions,
            accounts = accounts,
            categories = categories,
            typeFilter = filter.type,
            accountFilter = filter.account,
            query = filter.query.orEmpty(),
            monthOffset = filter.monthOffset
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionsUiState())

    fun setTypeFilter(type: TransactionType?) {
        typeFilter.value = type
    }

    fun setAccountFilter(accountId: Long?) {
        accountFilter.value = accountId
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun shiftMonth(offset: Int) {
        monthOffset.value = offset
    }

    fun clearError() {
        _error.value = null
    }

    fun addManual(input: ManualTransactionInput): Boolean {
        val now = clock.millis()
        val transaction = TransactionEntity(
            type = input.type,
            status = TransactionStatus.CONFIRMED,
            direction = TransactionValidator.expectedDirectionFor(input.type, isSettlement = false),
            amount = input.amount,
            feeAmount = if (input.type == TransactionType.TRANSFER) input.feeAmount else 0L,
            occurredAt = now,
            createdAt = now,
            updatedAt = now,
            accountId = input.accountId,
            targetAccountId = input.targetAccountId.takeIf { input.type == TransactionType.TRANSFER },
            categoryId = input.categoryId,
            counterparty = input.counterparty?.trim()?.takeIf { it.isNotEmpty() },
            note = input.note?.trim()?.takeIf { it.isNotEmpty() }
        )
        val errors = TransactionValidator.validate(transaction)
        if (errors.isNotEmpty()) {
            _error.value = when (errors.first()) {
                TransactionValidator.AMOUNT_MUST_BE_POSITIVE -> "Nominal harus lebih dari 0"
                TransactionValidator.ACCOUNT_REQUIRED_FOR_CONFIRMED -> "Pilih akun"
                TransactionValidator.TRANSFER_TARGET_REQUIRED -> "Pilih akun tujuan"
                TransactionValidator.TRANSFER_TARGET_MUST_DIFFER -> "Akun tujuan harus berbeda"
                else -> "Data transaksi tidak valid"
            }
            return false
        }
        viewModelScope.launch {
            try {
                transactionRepository.insertManual(transaction)
                _error.value = null
            } catch (e: IllegalArgumentException) {
                _error.value = e.message ?: "Data transaksi tidak valid"
            }
        }
        return true
    }

    fun splitTransaction(parentId: Long, parts: List<SplitChildInput>): Boolean {
        val parent = uiState.value.transactions.firstOrNull { it.id == parentId }
        if (parent == null || parent.status != TransactionStatus.CONFIRMED || parent.isSplitParent ||
            parent.linkedTransactionId != null || parent.parentTransactionId != null
        ) {
            _error.value = "Transaksi tidak bisa dipecah"
            return false
        }
        if (parts.size < 2 || parts.any { it.amount <= 0L }) {
            _error.value = "Minimal 2 bagian dengan nominal lebih dari 0"
            return false
        }
        val sum = parts.fold(0L) { acc, part ->
            if (part.amount > Long.MAX_VALUE - acc) Long.MAX_VALUE else acc + part.amount
        }
        if (sum != parent.amount) {
            _error.value = "Jumlah bagian harus sama dengan ${parent.amount}"
            return false
        }
        viewModelScope.launch {
            when (transactionRepository.splitTransaction(parentId, parts)) {
                SplitOutcome.Success -> {
                    _error.value = null
                    _splitCompleted.emit(Unit)
                }
                SplitOutcome.NotFound -> _error.value = "Transaksi tidak ditemukan"
                SplitOutcome.NotEligible -> _error.value = "Transaksi tidak bisa dipecah"
                SplitOutcome.Invalid -> _error.value = "Pembagian tidak valid"
            }
        }
        return true
    }

    fun updateTransaction(updated: TransactionEntity): Boolean {
        val current = uiState.value.transactions.firstOrNull { it.id == updated.id }
        if (current == null || current.status != TransactionStatus.CONFIRMED ||
            current.isSplitParent || current.parentTransactionId != null || current.linkedTransactionId != null
        ) {
            _error.value = "Transaksi tidak dapat diedit"
            return false
        }
        val amount = updated.amount
        if (amount <= 0L) {
            _error.value = "Nominal harus lebih dari 0"
            return false
        }
        viewModelScope.launch {
            val success = transactionRepository.updateTransaction(updated)
            if (success) {
                _error.value = null
            } else {
                _error.value = "Gagal memperbarui transaksi"
            }
        }
        return true
    }

    fun currentTimeMillis(): Long = clock.millis()

    fun deleteTransaction(id: Long): Boolean {
        val current = uiState.value.transactions.firstOrNull { it.id == id }
        if (current == null || current.status != TransactionStatus.CONFIRMED) {
            _error.value = "Transaksi tidak dapat dihapus"
            return false
        }
        viewModelScope.launch {
            val success = transactionRepository.deleteTransaction(id, currentTimeMillis())
            if (success) {
                _error.value = null
            } else {
                _error.value = "Gagal menghapus transaksi"
            }
        }
        return true
    }

    private data class FilterCriteria(
        val type: TransactionType?,
        val account: Long?,
        val query: String?,
        val monthOffset: Int
    )
}
