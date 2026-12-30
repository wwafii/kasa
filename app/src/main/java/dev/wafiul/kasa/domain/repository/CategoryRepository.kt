package dev.wafiul.kasa.domain.repository

import dev.wafiul.kasa.data.local.entity.CategoryEntity
import dev.wafiul.kasa.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow

interface CategoryRepository {
    fun observeActive(): Flow<List<CategoryEntity>>

    fun observeActiveByType(type: TransactionType): Flow<List<CategoryEntity>>

    suspend fun insert(category: CategoryEntity): Long

    suspend fun seedDefaultsIfEmpty()
}
