package dev.wafiul.kasa.domain.repository

import dev.wafiul.kasa.data.local.entity.BudgetEntity
import dev.wafiul.kasa.data.local.entity.BudgetWithCategory
import kotlinx.coroutines.flow.Flow

interface BudgetRepository {

    /** Menyimpan atau memperbarui anggaran untuk kategori dalam bulan tertentu. */
    suspend fun setBudget(categoryId: Long, yearMonth: String, amountLimit: Long): Boolean

    /** Menghapus anggaran untuk kategori dalam bulan tertentu. */
    suspend fun deleteBudget(categoryId: Long, yearMonth: String): Boolean

    /** Mencari anggaran untuk kategori dan bulan tertentu. */
    suspend fun findBudget(categoryId: Long, yearMonth: String): BudgetEntity?

    /** Mengamati semua anggaran untuk bulan tertentu (dengan nama kategori). */
    fun observeBudgetsByMonth(yearMonth: String): Flow<List<BudgetWithCategory>>

    /** Total yang sudah dihabiskan untuk kategori dalam bulan tertentu. */
    suspend fun spentByCategoryAndMonth(categoryId: Long, yearMonth: String): Long
}
