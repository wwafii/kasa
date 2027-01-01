package dev.wafiul.kasa.ui.budget

import dev.wafiul.kasa.data.local.entity.BudgetEntity
import dev.wafiul.kasa.data.local.dao.BudgetWithCategory
import dev.wafiul.kasa.domain.repository.BudgetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeBudgetRepository : BudgetRepository {
    val budgets = MutableStateFlow<Map<Pair<Long, String>, BudgetEntity>>(emptyMap())

    override suspend fun setBudget(categoryId: Long, yearMonth: String, amountLimit: Long): Boolean {
        if (amountLimit < 0L) return false
        val now = System.currentTimeMillis()
        val existing = budgets.value.entries.firstOrNull { it.key.first == categoryId && it.key.second == yearMonth }?.value
        val entity = BudgetEntity(
            categoryId = categoryId,
            yearMonth = yearMonth,
            amountLimit = amountLimit,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        budgets.value = budgets.value + (Pair(categoryId, yearMonth) to entity)
        return true
    }

    override suspend fun deleteBudget(categoryId: Long, yearMonth: String): Boolean {
        val before = budgets.value.size
        budgets.value = budgets.value.filter { (key, _) -> !(key.first == categoryId && key.second == yearMonth) }
        return budgets.value.size < before
    }

    override suspend fun findBudget(categoryId: Long, yearMonth: String): BudgetEntity? =
        budgets.value.entries.firstOrNull { it.key.first == categoryId && it.key.second == yearMonth }?.value

    override fun observeBudgetsByMonth(yearMonth: String): Flow<List<BudgetWithCategory>> =
        budgets.map { budgetsMap ->
            budgetsMap.entries
                .filter { it.key.second == yearMonth }
                .map { (key, budget) ->
                    BudgetWithCategory(
                        budget = budget,
                        categoryName = "Category ${key.first}",
                        categoryType = "EXPENSE",
                        spent = 0L
                    )
                }
        }

    override suspend fun spentByCategoryAndMonth(categoryId: Long, yearMonth: String): Long = 0L
}
