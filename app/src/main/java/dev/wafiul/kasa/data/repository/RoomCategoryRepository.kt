package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.CategoryEntity
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.domain.policy.CategoryDefaults
import dev.wafiul.kasa.domain.repository.CategoryRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class RoomCategoryRepository @Inject constructor(
    private val db: KasaDatabase
) : CategoryRepository {

    override fun observeActive(): Flow<List<CategoryEntity>> = db.categoryDao().observeActive()

    override fun observeActiveByType(type: TransactionType): Flow<List<CategoryEntity>> =
        db.categoryDao().observeActiveByType(type)

    override suspend fun insert(category: CategoryEntity): Long {
        require(category.name.isNotBlank()) { "Category name must not be blank" }
        return db.categoryDao().insert(category)
    }

    override suspend fun seedDefaultsIfEmpty() {
        db.categoryDao().seedDefaultsIfEmpty(CategoryDefaults.entries)
    }
}
