package dev.wafiul.kasa.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType

@Entity(
    tableName = "rules",
    indices = [
        Index("isEnabled", "priority"),
        Index("assignCategoryId"),
        Index("assignAccountId"),
        Index("assignTargetAccountId"),
        Index("markAsSettlementOf")
    ],
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["assignCategoryId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["assignAccountId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["assignTargetAccountId"],
            onDelete = ForeignKey.SET_NULL
        )
    ]
)
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isEnabled: Boolean = true,
    val priority: Int = 0,
    val matchSourcePackage: String? = null,
    val matchDirection: Direction? = null,
    val matchCounterpartyContains: String? = null,
    val matchAmountExact: Long? = null,
    val assignType: TransactionType,
    val assignCategoryId: Long? = null,
    val assignAccountId: Long? = null,
    val assignTargetAccountId: Long? = null,
    val assignStatus: TransactionStatus = TransactionStatus.CONFIRMED,
    val markAsSettlementOf: Long? = null,
    val createdAt: Long,
    val updatedAt: Long
)
