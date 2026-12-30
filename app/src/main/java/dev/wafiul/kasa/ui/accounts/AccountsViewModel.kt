package dev.wafiul.kasa.ui.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.domain.model.AccountBalance
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.repository.AccountRepository
import dev.wafiul.kasa.domain.repository.SettingsRepository
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AccountInput(
    val id: Long = 0L,
    val name: String = "",
    val type: AccountType = AccountType.BANK,
    val sourcePackage: String? = null,
    val initialBalance: Long = 0L
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock
) : ViewModel() {

    val balances: StateFlow<List<AccountBalance>> = accountRepository.observeBalances()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val supportedPackages: Set<String> = settingsRepository.supportedPackages

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun clearError() {
        _error.value = null
    }

    fun save(input: AccountInput): Boolean {
        if (input.name.isBlank() || input.initialBalance < 0L) {
            _error.value = "Nama wajib diisi dan saldo awal tidak boleh negatif"
            return false
        }
        val existing = balances.value.firstOrNull { it.account.id == input.id }?.account
        val now = clock.millis()
        val account = AccountEntity(
            id = input.id,
            name = input.name.trim(),
            type = input.type,
            sourcePackage = input.sourcePackage,
            initialBalance = input.initialBalance,
            isActive = true,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        viewModelScope.launch {
            try {
                accountRepository.save(account)
                _error.value = null
            } catch (e: IllegalArgumentException) {
                _error.value = e.message ?: "Data akun tidak valid"
            }
        }
        return true
    }
}
