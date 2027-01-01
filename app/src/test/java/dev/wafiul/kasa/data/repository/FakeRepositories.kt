package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.dao.CashflowSummary
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.CategoryEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.AccountBalance
import dev.wafiul.kasa.domain.model.LoanItem
import dev.wafiul.kasa.domain.model.PendingTriageItem
import dev.wafiul.kasa.domain.model.SplitOutcome
import dev.wafiul.kasa.domain.model.TriageOutcome
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.SplitChildInput
import dev.wafiul.kasa.domain.policy.SplitPlanner
import dev.wafiul.kasa.domain.policy.TriageAction
import dev.wafiul.kasa.domain.policy.TransactionValidator
import dev.wafiul.kasa.domain.repository.AccountRepository
import dev.wafiul.kasa.domain.repository.CategoryRepository
import dev.wafiul.kasa.domain.repository.SettingsRepository
import dev.wafiul.kasa.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged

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
    ): Flow<List<TransactionEntity>> = transactions.map { rows ->
        rows.filter { tx ->
            tx.isSplitParent.not() &&
                (type == null || tx.type == type) &&
                (status == null || tx.status == status) &&
                (accountId == null || tx.accountId == accountId || tx.targetAccountId == accountId) &&
                (q == null || tx.counterparty?.contains(q, ignoreCase = true) == true ||
                    tx.note?.contains(q, ignoreCase = true) == true) &&
                tx.occurredAt in from..to
        }.sortedWith(compareByDescending<TransactionEntity> { it.occurredAt }.thenByDescending { it.id })
    }.distinctUntilChanged()

    override fun observePending(): Flow<List<TransactionEntity>> = transactions.map { rows ->
        rows.filter { it.status == TransactionStatus.PENDING && !it.isSplitParent }
    }.distinctUntilChanged()

    override fun observePendingCount(): Flow<Int> =
        observePending().map { it.size }.distinctUntilChanged()

    override fun observePendingItems(): Flow<List<PendingTriageItem>> =
        triageRepository?.observePendingItems() ?: MutableStateFlow(emptyList())

    override fun observeMonthlyCashflow(from: Long, to: Long): Flow<CashflowSummary> = cashflow.asStateFlow()

    override fun observeAccountBalanceDelta(accountId: Long): Flow<Long> = MutableStateFlow(0L)

    override fun observeOutstanding(type: TransactionType): Flow<Long> = transactions.map { list ->
        list.filter {
            it.type == type && it.status == TransactionStatus.CONFIRMED && !it.isSettled && it.linkedTransactionId == null
        }.sumOf { tx -> (tx.amount - paidFor(tx.id)).coerceAtLeast(0L) }
    }

    override suspend fun triage(transactionId: Long, action: TriageAction, saveRule: Boolean): TriageOutcome =
        triageRepository?.triage(transactionId, action, saveRule) ?: TriageOutcome.NotFound

    override suspend fun ignorePending(transactionId: Long, now: Long): Boolean = onIgnore(transactionId, now)

    override suspend fun insertManual(transaction: TransactionEntity): Long {
        val nextId = (transactions.value.maxOfOrNull { it.id } ?: 0L) + 1L
        transactions.value = transactions.value + transaction.copy(id = nextId)
        return nextId
    }

    override suspend fun findOpenTargets(type: TransactionType): List<LoanItem> =
        openTargets(type, transactions.value)

    override fun observeOpenTargets(type: TransactionType): Flow<List<LoanItem>> =
        transactions.map { openTargets(type, it) }

    private fun openTargets(type: TransactionType, rows: List<TransactionEntity>): List<LoanItem> =
        rows
            .filter { it.type == type && it.status == TransactionStatus.CONFIRMED && !it.isSettled && it.linkedTransactionId == null }
            .map { tx ->
                val paid = paidFor(tx.id, rows)
                LoanItem(tx, paid, (tx.amount - paid).coerceAtLeast(0L))
            }

    override suspend fun recordSettlement(originalId: Long, amount: Long, accountId: Long, now: Long): Boolean {
        val original = transactions.value.firstOrNull { it.id == originalId } ?: return false
        val paid = paidFor(originalId)
        if (amount <= 0L || amount > original.amount - paid) return false
        val nextId = (transactions.value.maxOfOrNull { it.id } ?: 0L) + 1L
        val settlement = TransactionEntity(
            id = nextId,
            type = original.type,
            status = TransactionStatus.CONFIRMED,
            direction = TransactionValidator.expectedDirectionFor(original.type, isSettlement = true),
            amount = amount,
            occurredAt = now,
            createdAt = now,
            updatedAt = now,
            accountId = accountId,
            counterparty = original.counterparty,
            linkedTransactionId = originalId
        )
        transactions.value = transactions.value.map {
            if (it.id == originalId) it.copy(isSettled = paid + amount >= it.amount, updatedAt = now) else it
        } + settlement
        return true
    }

    override suspend fun splitTransaction(parentId: Long, inputs: List<SplitChildInput>): SplitOutcome {
        val current = transactions.value.firstOrNull { it.id == parentId } ?: return SplitOutcome.NotFound
        if (current.status != TransactionStatus.CONFIRMED || current.isSplitParent ||
            current.parentTransactionId != null || current.linkedTransactionId != null
        ) return SplitOutcome.NotEligible
        val plan = try {
            SplitPlanner.build(current, inputs, current.updatedAt)
        } catch (e: IllegalArgumentException) {
            return SplitOutcome.Invalid
        }
        var nextId = (transactions.value.maxOfOrNull { it.id } ?: 0L) + 1L
        val children = plan.children.map { it.copy(id = nextId++) }
        transactions.value = transactions.value.map {
            if (it.id == parentId) plan.container else it
        } + children
        return SplitOutcome.Success
    }

    private fun paidFor(originalId: Long, rows: List<TransactionEntity> = transactions.value): Long =
        rows
            .filter { it.linkedTransactionId == originalId && it.status == TransactionStatus.CONFIRMED }
            .sumOf { it.amount }

    override suspend fun updateTransaction(entity: TransactionEntity): Boolean {
        val index = transactions.value.indexOfFirst { it.id == entity.id }
        if (index < 0) return false
        val current = transactions.value[index]
        if (current.status != TransactionStatus.CONFIRMED || current.isSplitParent ||
            current.parentTransactionId != null || current.linkedTransactionId != null
        ) return false
        transactions.value = transactions.value.map {
            if (it.id == entity.id) entity.copy(status = TransactionStatus.CONFIRMED) else it
        }
        return true
    }

    override suspend fun deleteTransaction(id: Long, now: Long): Boolean {
        val index = transactions.value.indexOfFirst { it.id == id }
        if (index < 0) return false
        val current = transactions.value[index]
        if (current.status != TransactionStatus.CONFIRMED || current.isSplitParent ||
            current.parentTransactionId != null || current.linkedTransactionId != null
        ) return false
        transactions.value = transactions.value.map {
            if (it.id == id) it.copy(status = TransactionStatus.DELETED, updatedAt = now) else it
        }
        return true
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
        if (account.id != 0L && index < 0) throw IllegalArgumentException("Akun tidak ditemukan")
        if (index >= 0) existing[index] = account else existing += account.copy(id = (existing.maxOfOrNull { it.id } ?: 0L) + 1L)
        accounts.value = existing
        return if (index >= 0) account.id else existing.last().id
    }
}

class FakeCategoryRepository : CategoryRepository {
    var seedCalls = 0
    val categories = MutableStateFlow<List<CategoryEntity>>(emptyList())
    override fun observeActive(): Flow<List<CategoryEntity>> = categories.asStateFlow()
    override fun observeActiveByType(type: TransactionType): Flow<List<CategoryEntity>> = categories.map { rows ->
        rows.filter { it.isActive && it.type == type }
    }.distinctUntilChanged()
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
        monitoredPackagesOverride.value = packages intersect supportedPackages
    }

    override suspend fun setPackageEnabled(packageName: String, enabled: Boolean) {
        require(packageName in supportedPackages)
        val effective = if (monitoredPackagesOverride.value.isEmpty()) {
            supportedPackages
        } else {
            monitoredPackagesOverride.value intersect supportedPackages
        }
        val next = if (enabled) effective + packageName else effective - packageName
        monitoredPackagesOverride.value = if (next.containsAll(supportedPackages)) emptySet() else next
    }

    override suspend fun setRawTextRetentionDays(days: Int) {
        rawTextRetentionDays.value = days
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        onboardingCompleted.value = completed
    }

    override suspend fun isNotificationListenerEnabled(): Boolean = listenerEnabled
    override suspend fun isNotificationPermissionGranted(): Boolean = notificationGranted
    override fun notificationListenerSettingsIntent(): android.content.Intent = android.content.Intent()
    override fun appNotificationSettingsIntent(): android.content.Intent = android.content.Intent()
}
