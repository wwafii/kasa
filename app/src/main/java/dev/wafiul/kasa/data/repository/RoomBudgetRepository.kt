package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.dao.BudgetDao
import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.BudgetEntity
import dev.wafiul.kasa.data.local.entity.BudgetWithCategory
import dev.wafiul.kasa.domain.repository.BudgetRepository
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class RoomBudgetRepository @Inject constructor(
    private val db: KasaDatabase,
    private val clock: Clock
) : BudgetRepository {

    override suspend fun setBudget(categoryId: Long, yearMonth: String, amountLimit: Long): Boolean {
        require(amountLimit >= 0L) { "Amount limit must be non-negative" }
        val now = clock.millis()
        val existing = db.budgetDao().findByCategoryAndMonth(categoryId, yearMonth)
        val entity = BudgetEntity(
            categoryId = categoryId,
            yearMonth = yearMonth,
            amountLimit = amountLimit,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        val rows = db.budgetDao().insert(entity)
        return rows > 0
    }

    override suspend fun deleteBudget(categoryId: Long, yearMonth: String): Boolean {
        val rows = db.budgetDao().delete(categoryId, yearMonth)
        return rows > 0
    }

    override suspend fun findBudget(categoryId: Long, yearMonth: String): BudgetEntity? =
        db.budgetDao().findByCategoryAndMonth(categoryId, yearMonth)

    override fun observeBudgetsByMonth(yearMonth: String): Flow<List<BudgetWithCategory>> =
        db.budgetDao().observeWithCategory(yearMonth)

    override suspend fun spentByCategoryAndMonth(categoryId: Long, yearMonth: String): Long =
        db.budgetDao().spentByCategoryAndMonth(categoryId, yearMonth)
}
