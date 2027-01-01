package dev.wafiul.kasa.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["targetAccountId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = RuleEntity::class,
            parentColumns = ["id"],
            childColumns = ["ruleId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentTransactionId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["linkedTransactionId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("status", "occurredAt"),
        Index("accountId", "occurredAt"),
        Index("targetAccountId"),
        Index("categoryId"),
        Index("ruleId"),
        Index("type", "status", "isSettled"),
        Index("dedupHash", "createdAt"),
        Index(value = ["sourceNotificationKey"], unique = true),
        Index("parentTransactionId"),
        Index("linkedTransactionId"),
        Index("sourcePackage", "occurredAt"),
        Index("createdAt")
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TransactionType,
    val status: TransactionStatus,
    val direction: Direction,
    val amount: Long,
    val feeAmount: Long = 0L,
    val occurredAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val accountId: Long? = null,
    val targetAccountId: Long? = null,
    val categoryId: Long? = null,
    val counterparty: String? = null,
    val note: String? = null,
    val rawNotificationText: String? = null,
    val sourcePackage: String? = null,
    val sourceNotificationKey: String? = null,
    val dedupHash: String? = null,
    val parserKey: String? = null,
    val parentTransactionId: Long? = null,
    val isSplitParent: Boolean = false,
    val linkedTransactionId: Long? = null,
    val isSettled: Boolean = false,
    val ruleId: Long? = null
)
