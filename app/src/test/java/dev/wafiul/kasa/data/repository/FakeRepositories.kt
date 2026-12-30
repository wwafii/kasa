package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.dao.CashflowSummary
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.CategoryEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.AccountBalance
import dev.wafiul.kasa.domain.model.PendingTriageItem
import dev.wafiul.kasa.domain.model.TriageOutcome
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.TriageAction
import dev.wafiul.kasa.domain.repository.AccountRepository
import dev.wafiul.kasa.domain.repository.CategoryRepository
import dev.wafiul.kasa.domain.repository.SettingsRepository
import dev.wafiul.kasa.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.asStateFlow

class FakeTransactionRepository(
    private val triageRepository: TriageRepository? = null,
    private val onIgnore: (Long, Long) -> Boolean = { _, _ -> true }
) : TransactionRepository {
    val transactions = MutableStateFlow<List<TransactionEntity>>(emptyList())
    val cashflow = MutableStateFlow(CashflowSummary(0L, 0L))

    override fun observeFiltered(
        type: TransactionType?,
        status: TransactionStatus?,
        accountId: Long?,
        q: String?,
        from: Long,
        to: Long
    ): Flow<List<TransactionEntity>> = transactions.asStateFlow()

    override fun observePending(): Flow<List<TransactionEntity>> = MutableStateFlow(
        transactions.value.filter { it.status == TransactionStatus.PENDING }
    )

    override fun observePendingItems(): Flow<List<PendingTriageItem>> =
        triageRepository?.observePendingItems() ?: MutableStateFlow(emptyList())

    override fun observeMonthlyCashflow(from: Long, to: Long): Flow<CashflowSummary> = cashflow.asStateFlow()

    override fun observeAccountBalanceDelta(accountId: Long): Flow<Long> = MutableStateFlow(0L)

    override fun observeOutstanding(type: TransactionType): Flow<Long> = MutableStateFlow(0L)

    override suspend fun triage(transactionId: Long, action: TriageAction, saveRule: Boolean): TriageOutcome =
        triageRepository?.triage(transactionId, action, saveRule) ?: TriageOutcome.NotFound

    override suspend fun ignorePending(transactionId: Long, now: Long): Boolean = onIgnore(transactionId, now)

    override suspend fun insertManual(transaction: TransactionEntity): Long {
        transactions.value = transactions.value + transaction.copy(id = (transactions.value.maxOfOrNull { it.id } ?: 0L) + 1L)
        return transactions.value.last().id
    }
}

class FakeAccountRepository : AccountRepository {
    val accounts = MutableStateFlow<List<AccountEntity>>(emptyList())
    override fun observeAll(): Flow<List<AccountEntity>> = accounts.asStateFlow()
    override fun observeBalances(): Flow<List<AccountBalance>> =
        accounts.map { list -> list.map { AccountBalance(it, it.initialBalance) } }
    override suspend fun save(account: AccountEntity): Long {
        val existing = accounts.value.toMutableList()
        val index = existing.indexOfFirst { it.id == account.id }
        if (index >= 0) existing[index] = account else existing += account.copy(id = (existing.maxOfOrNull { it.id } ?: 0L) + 1L)
        accounts.value = existing
        return if (index >= 0) account.id else existing.last().id
    }
}

class FakeCategoryRepository : CategoryRepository {
    var seedCalls = 0
    val categories = MutableStateFlow<List<CategoryEntity>>(emptyList())
    override fun observeActive(): Flow<List<CategoryEntity>> = categories.asStateFlow()
    override fun observeActiveByType(type: TransactionType): Flow<List<CategoryEntity>> = categories.asStateFlow()
    override suspend fun insert(category: CategoryEntity): Long = 1L
    override suspend fun seedDefaultsIfEmpty() { seedCalls++ }
}

class FakeSettingsRepository(
    override val supportedPackages: Set<String> = emptySet()
) : SettingsRepository {
    override val monitoredPackagesOverride = MutableStateFlow<Set<String>>(emptySet())
    override val rawTextRetentionDays = MutableStateFlow(7)
    override val onboardingCompleted = MutableStateFlow(false)
    var listenerEnabled = false
    var notificationGranted = false

    override suspend fun setMonitoredPackagesOverride(packages: Set<String>) {
        monitoredPackagesOverride.value = packages
    }

    override suspend fun setRawTextRetentionDays(days: Int) {
        rawTextRetentionDays.value = days
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        onboardingCompleted.value = completed
    }

    override fun isNotificationListenerEnabled(): Boolean = listenerEnabled
    override fun isNotificationPermissionGranted(): Boolean = notificationGranted
    override fun notificationListenerSettingsIntent(): android.content.Intent = android.content.Intent()
    override fun appNotificationSettingsIntent(): android.content.Intent = android.content.Intent()
}
