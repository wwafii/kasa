package dev.wafiul.kasa.engine.support

import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType

fun testAccount(
    id: Long,
    sourcePackage: String? = "com.bca",
    hint: String? = null,
    isActive: Boolean = true,
    name: String = "Account $id"
): AccountEntity = AccountEntity(
    id = id,
    name = name,
    type = AccountType.BANK,
    sourcePackage = sourcePackage,
    accountHint = hint,
    initialBalance = 0L,
    isActive = isActive,
    createdAt = 0L,
    updatedAt = 0L
)

fun testRule(
    id: Long,
    priority: Int = 0,
    type: TransactionType = TransactionType.EXPENSE,
    matchPkg: String? = null,
    matchDir: Direction? = null,
    matchCp: String? = null,
    matchAmount: Long? = null,
    categoryId: Long? = null,
    accountId: Long? = null,
    targetAccountId: Long? = null,
    status: TransactionStatus = TransactionStatus.CONFIRMED,
    settlementOf: Long? = null,
    enabled: Boolean = true
): RuleEntity = RuleEntity(
    id = id,
    name = "Rule $id",
    isEnabled = enabled,
    priority = priority,
    matchSourcePackage = matchPkg,
    matchDirection = matchDir,
    matchCounterpartyContains = matchCp,
    matchAmountExact = matchAmount,
    assignType = type,
    assignCategoryId = categoryId,
    assignAccountId = accountId,
    assignTargetAccountId = targetAccountId,
    assignStatus = status,
    markAsSettlementOf = settlementOf,
    createdAt = 0L,
    updatedAt = 0L
)

fun testCategory(
    id: Long = 0L,
    name: String = "Category $id",
    type: TransactionType = TransactionType.EXPENSE,
    isActive: Boolean = true,
    isSystem: Boolean = false
): dev.wafiul.kasa.data.local.entity.CategoryEntity = dev.wafiul.kasa.data.local.entity.CategoryEntity(
    id = id,
    name = name,
    type = type,
    iconKey = "category_default",
    colorToken = "#FFC53B3B",
    isSystem = isSystem,
    isActive = isActive
)

fun testTx(
    id: Long = 0L,
    type: TransactionType = TransactionType.EXPENSE,
    status: TransactionStatus = TransactionStatus.CONFIRMED,
    direction: Direction = Direction.OUT,
    amount: Long = 100_000L,
    fee: Long = 0L,
    accountId: Long? = 1L,
    targetAccountId: Long? = null,
    linkedId: Long? = null,
    isSettled: Boolean = false,
    isSplitParent: Boolean = false,
    parentId: Long? = null,
    createdAt: Long = 100_000L,
    occurredAt: Long = createdAt,
    sourceKey: String? = null,
    dedupHash: String? = null,
    categoryId: Long? = null,
    counterparty: String? = null
): TransactionEntity = TransactionEntity(
    id = id,
    type = type,
    status = status,
    direction = direction,
    amount = amount,
    feeAmount = fee,
    occurredAt = occurredAt,
    createdAt = createdAt,
    updatedAt = createdAt,
    accountId = accountId,
    targetAccountId = targetAccountId,
    categoryId = categoryId,
    counterparty = counterparty,
    linkedTransactionId = linkedId,
    isSettled = isSettled,
    parentTransactionId = parentId,
    isSplitParent = isSplitParent,
    sourceNotificationKey = sourceKey,
    dedupHash = dedupHash
)
