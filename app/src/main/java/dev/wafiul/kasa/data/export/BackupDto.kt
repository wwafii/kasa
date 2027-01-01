package dev.wafiul.kasa.data.export

import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import kotlinx.serialization.Serializable

/**
 * Data Transfer Object untuk backup/restore.
 *
 * `rawNotificationText` sengaja DIEKSKLUSI (privasi: C9). Hanya data terstruktur
 * diekspor agar file backup tidak membocorkan isi notifikasi m-banking asli.
 */
@Serializable
data class AccountDto(
    val id: Long,
    val name: String,
    val type: AccountType,
    val sourcePackage: String?,
    val accountHint: String?,
    val initialBalance: Long,
    val currency: String,
    val isActive: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class CategoryDto(
    val id: Long,
    val name: String,
    val type: TransactionType,
    val iconKey: String,
    val colorToken: String,
    val isSystem: Boolean,
    val isActive: Boolean
)

@Serializable
data class TransactionDto(
    val id: Long,
    val type: TransactionType,
    val status: TransactionStatus,
    val direction: Direction,
    val amount: Long,
    val feeAmount: Long,
    val occurredAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val accountId: Long?,
    val targetAccountId: Long?,
    val categoryId: Long?,
    val counterparty: String?,
    val note: String?,
    // rawNotificationText dieksklusi untuk privasi
    val sourcePackage: String?,
    val sourceNotificationKey: String?,
    val dedupHash: String?,
    val parserKey: String?,
    val parentTransactionId: Long?,
    val isSplitParent: Boolean,
    val linkedTransactionId: Long?,
    val isSettled: Boolean,
    val ruleId: Long?
)

@Serializable
data class RuleDto(
    val id: Long,
    val name: String,
    val isEnabled: Boolean,
    val priority: Int,
    val matchSourcePackage: String?,
    val matchDirection: Direction?,
    val matchCounterpartyContains: String?,
    val matchAmountExact: Long?,
    val assignType: TransactionType,
    val assignCategoryId: Long?,
    val assignAccountId: Long?,
    val assignTargetAccountId: Long?,
    val assignStatus: TransactionStatus,
    val markAsSettlementOf: Long?,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BudgetDto(
    val categoryId: Long,
    val yearMonth: String,
    val amountLimit: Long,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BackupDto(
    val version: Int = 1,
    val exportedAt: Long,
    val accounts: List<AccountDto>,
    val categories: List<CategoryDto>,
    val transactions: List<TransactionDto>,
    val rules: List<RuleDto>,
    val budgets: List<BudgetDto>
)

/** Hasil impor backup: jumlah baris per tabel yang berhasil ditulis. */
data class ImportResult(
    val accounts: Int,
    val categories: Int,
    val transactions: Int,
    val rules: Int,
    val budgets: Int
)
