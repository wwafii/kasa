package dev.wafiul.kasa.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import dev.wafiul.kasa.data.local.entity.BudgetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BudgetEntity): Long

    @Update
    suspend fun update(entity: BudgetEntity): Int

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId AND yearMonth = :yearMonth")
    suspend fun delete(categoryId: Long, yearMonth: String): Int

    @Query("SELECT * FROM budgets WHERE categoryId = :categoryId AND yearMonth = :yearMonth")
    suspend fun findByCategoryAndMonth(categoryId: Long, yearMonth: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth ORDER BY categoryId ASC")
    fun observeByMonth(yearMonth: String): Flow<List<BudgetEntity>>

    @Query("""
        SELECT b.*, c.name AS categoryName, c.type AS categoryType,
        COALESCE((
            SELECT SUM(
                CASE WHEN t.type = 'EXPENSE' THEN t.amount ELSE 0 END
            )
            FROM transactions t
            WHERE t.status = 'CONFIRMED'
              AND t.isSplitParent = 0
              AND t.categoryId = b.categoryId
              AND strftime('%Y-%m', t.occurredAt / 1000, 'unixepoch') = b.yearMonth
        ), 0) AS spent
        FROM budgets b
        JOIN categories c ON c.id = b.categoryId
        WHERE b.yearMonth = :yearMonth
        ORDER BY c.name ASC
    """)
    fun observeWithCategory(yearMonth: String): Flow<List<BudgetWithCategory>>

    @Query("""
        SELECT COALESCE(SUM(
            CASE WHEN t.type = 'EXPENSE' THEN t.amount ELSE 0 END
        ), 0) AS spent
        FROM transactions t
        WHERE t.status = 'CONFIRMED'
          AND t.isSplitParent = 0
          AND t.categoryId = :categoryId
          AND strftime('%Y-%m', t.occurredAt / 1000, 'unixepoch') = :yearMonth
    """)
    suspend fun spentByCategoryAndMonth(categoryId: Long, yearMonth: String): Long

    @Query("SELECT * FROM budgets")
    suspend fun getAll(): List<BudgetEntity>

    @Query("DELETE FROM budgets")
    suspend fun deleteAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<BudgetEntity>): List<Long>
}

data class BudgetWithCategory(
    @Embedded(prefix = "") val budget: BudgetEntity,
    val categoryName: String,
    val categoryType: String,
    val spent: Long
)
