package dev.wafiul.kasa.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.wafiul.kasa.domain.model.AccountType

@Entity(
    tableName = "accounts",
    indices = [Index("sourcePackage", "isActive")]
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    val sourcePackage: String? = null,
    val accountHint: String? = null,
    val initialBalance: Long = 0L,
    val currency: String = "IDR",
    val isActive: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long
)
