package dev.wafiul.kasa.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.wafiul.kasa.domain.model.TransactionType

/**
 * Anggaran bulanan per kategori.
 * `yearMonth` diformat sebagai "YYYY-MM" (contoh: "2027-01").
 * `amountLimit` adalah batas pengeluaran dalam rupiah (Long, tanpa desimal).
 */
@Entity(
    tableName = "budgets",
    primaryKeys = ["categoryId", "yearMonth"],
    indices = [Index("yearMonth")],
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class BudgetEntity(
    val categoryId: Long,
    val yearMonth: String,
    val amountLimit: Long,
    val createdAt: Long,
    val updatedAt: Long
)
