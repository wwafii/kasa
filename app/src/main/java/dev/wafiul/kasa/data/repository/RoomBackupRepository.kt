package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.export.BackupDto
import dev.wafiul.kasa.data.export.CsvBackupSerializer
import dev.wafiul.kasa.data.export.ImportResult
import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.BudgetEntity
import dev.wafiul.kasa.data.local.entity.CategoryEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.repository.BackupRepository
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomBackupRepository @Inject constructor(
    private val db: KasaDatabase,
    private val clock: Clock
) : BackupRepository {

    private val csvSerializer = CsvBackupSerializer()

    override suspend fun exportJson(): BackupDto =
        BackupDto(
            exportedAt = clock.millis(),
            accounts = db.accountDao().getAll().map { accountToDto(it) },
            categories = db.categoryDao().getAll().map { categoryToDto(it) },
            transactions = db.transactionDao().getAll().map { transactionToDto(it) },
            rules = db.ruleDao().getAll().map { ruleToDto(it) },
            budgets = db.budgetDao().getAll().map { budgetToDto(it) }
        )

    override suspend fun importJson(backup: BackupDto): ImportResult {
        // Hapus dalam urutan aman FK: transaksi dulu (merujuk tabel lain)
        db.transactionDao().deleteAll()
        db.accountDao().deleteAll()
        db.categoryDao().deleteAll()
        db.ruleDao().deleteAll()
        db.budgetDao().deleteAll()

        val accountsCount = db.accountDao().insertAll(backup.accounts.map { accountToEntity(it) }).size
        val categoriesCount = db.categoryDao().insertAll(backup.categories.map { categoryToEntity(it) }).size
        val rulesCount = db.ruleDao().insertAll(backup.rules.map { ruleToEntity(it) }).size
        val budgetsCount = db.budgetDao().insertAll(backup.budgets.map { budgetToEntity(it) }).size
        val transactionsCount = db.transactionDao().insertAll(backup.transactions.map { transactionToEntity(it) }).size

        return ImportResult(accountsCount, categoriesCount, transactionsCount, rulesCount, budgetsCount)
    }

    override suspend fun exportCsvTransactions(): String =
        csvSerializer.serializeTransactions(db.transactionDao().getAll().map { transactionToDto(it) })
}

// ============================================================================
// Mapping Entity <-> DTO (private top-level, file-visible)
// rawNotificationText sengaja tidak di-copy (privasi: C9)
// ============================================================================

private fun accountToDto(e: AccountEntity) =
    dev.wafiul.kasa.data.export.AccountDto(
        id = e.id,
        name = e.name,
        type = e.type,
        sourcePackage = e.sourcePackage,
        accountHint = e.accountHint,
        initialBalance = e.initialBalance,
        currency = e.currency,
        isActive = e.isActive,
        createdAt = e.createdAt,
        updatedAt = e.updatedAt
    )

private fun accountToEntity(dto: dev.wafiul.kasa.data.export.AccountDto) =
    AccountEntity(
        id = dto.id,
        name = dto.name,
        type = dto.type,
        sourcePackage = dto.sourcePackage,
        accountHint = dto.accountHint,
        initialBalance = dto.initialBalance,
        currency = dto.currency,
        isActive = dto.isActive,
        createdAt = dto.createdAt,
        updatedAt = dto.updatedAt
    )

private fun categoryToDto(e: CategoryEntity) =
    dev.wafiul.kasa.data.export.CategoryDto(
        id = e.id,
        name = e.name,
        type = e.type,
        iconKey = e.iconKey,
        colorToken = e.colorToken,
        isSystem = e.isSystem,
        isActive = e.isActive
    )

private fun categoryToEntity(dto: dev.wafiul.kasa.data.export.CategoryDto) =
    CategoryEntity(
        id = dto.id,
        name = dto.name,
        type = dto.type,
        iconKey = dto.iconKey,
        colorToken = dto.colorToken,
        isSystem = dto.isSystem,
        isActive = dto.isActive
    )

private fun transactionToDto(e: TransactionEntity) =
    dev.wafiul.kasa.data.export.TransactionDto(
        id = e.id,
        type = e.type,
        status = e.status,
        direction = e.direction,
        amount = e.amount,
        feeAmount = e.feeAmount,
        occurredAt = e.occurredAt,
        createdAt = e.createdAt,
        updatedAt = e.updatedAt,
        accountId = e.accountId,
        targetAccountId = e.targetAccountId,
        categoryId = e.categoryId,
        counterparty = e.counterparty,
        note = e.note,
        sourcePackage = e.sourcePackage,
        sourceNotificationKey = e.sourceNotificationKey,
        dedupHash = e.dedupHash,
        parserKey = e.parserKey,
        parentTransactionId = e.parentTransactionId,
        isSplitParent = e.isSplitParent,
        linkedTransactionId = e.linkedTransactionId,
        isSettled = e.isSettled,
        ruleId = e.ruleId
    )

private fun transactionToEntity(dto: dev.wafiul.kasa.data.export.TransactionDto) =
    TransactionEntity(
        id = dto.id,
        type = dto.type,
        status = dto.status,
        direction = dto.direction,
        amount = dto.amount,
        feeAmount = dto.feeAmount,
        occurredAt = dto.occurredAt,
        createdAt = dto.createdAt,
        updatedAt = dto.updatedAt,
        accountId = dto.accountId,
        targetAccountId = dto.targetAccountId,
        categoryId = dto.categoryId,
        counterparty = dto.counterparty,
        note = dto.note,
        rawNotificationText = null,
        sourcePackage = dto.sourcePackage,
        sourceNotificationKey = dto.sourceNotificationKey,
        dedupHash = dto.dedupHash,
        parserKey = dto.parserKey,
        parentTransactionId = dto.parentTransactionId,
        isSplitParent = dto.isSplitParent,
        linkedTransactionId = dto.linkedTransactionId,
        isSettled = dto.isSettled,
        ruleId = dto.ruleId
    )

private fun ruleToDto(e: RuleEntity) =
    dev.wafiul.kasa.data.export.RuleDto(
        id = e.id,
        name = e.name,
        isEnabled = e.isEnabled,
        priority = e.priority,
        matchSourcePackage = e.matchSourcePackage,
        matchDirection = e.matchDirection,
        matchCounterpartyContains = e.matchCounterpartyContains,
        matchAmountExact = e.matchAmountExact,
        assignType = e.assignType,
        assignCategoryId = e.assignCategoryId,
        assignAccountId = e.assignAccountId,
        assignTargetAccountId = e.assignTargetAccountId,
        assignStatus = e.assignStatus,
        markAsSettlementOf = e.markAsSettlementOf,
        createdAt = e.createdAt,
        updatedAt = e.updatedAt
    )

private fun ruleToEntity(dto: dev.wafiul.kasa.data.export.RuleDto) =
    RuleEntity(
        id = dto.id,
        name = dto.name,
        isEnabled = dto.isEnabled,
        priority = dto.priority,
        matchSourcePackage = dto.matchSourcePackage,
        matchDirection = dto.matchDirection,
        matchCounterpartyContains = dto.matchCounterpartyContains,
        matchAmountExact = dto.matchAmountExact,
        assignType = dto.assignType,
        assignCategoryId = dto.assignCategoryId,
        assignAccountId = dto.assignAccountId,
        assignTargetAccountId = dto.assignTargetAccountId,
        assignStatus = dto.assignStatus,
        markAsSettlementOf = dto.markAsSettlementOf,
        createdAt = dto.createdAt,
        updatedAt = dto.updatedAt
    )

private fun budgetToDto(e: BudgetEntity) =
    dev.wafiul.kasa.data.export.BudgetDto(
        categoryId = e.categoryId,
        yearMonth = e.yearMonth,
        amountLimit = e.amountLimit,
        createdAt = e.createdAt,
        updatedAt = e.updatedAt
    )

private fun budgetToEntity(dto: dev.wafiul.kasa.data.export.BudgetDto) =
    BudgetEntity(
        categoryId = dto.categoryId,
        yearMonth = dto.yearMonth,
        amountLimit = dto.amountLimit,
        createdAt = dto.createdAt,
        updatedAt = dto.updatedAt
    )
