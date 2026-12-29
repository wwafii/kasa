package dev.wafiul.kasa.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.wafiul.kasa.domain.model.TransactionType

@Entity(
    tableName = "categories",
    indices = [Index("type", "isActive")]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: TransactionType,
    val iconKey: String,
    val colorToken: String,
    val isSystem: Boolean = false,
    val isActive: Boolean = true
)
