package dev.wafiul.kasa.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import dev.wafiul.kasa.data.local.entity.RuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: RuleEntity): Long

    @Update
    suspend fun update(entity: RuleEntity)

    @Query("SELECT * FROM rules WHERE isEnabled = 1 ORDER BY priority DESC, id ASC")
    suspend fun findEnabledByPriority(): List<RuleEntity>

    @Query("SELECT * FROM rules ORDER BY priority DESC, id ASC")
    fun observeAll(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules")
    suspend fun getAll(): List<RuleEntity>

    @Query("DELETE FROM rules")
    suspend fun deleteAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<RuleEntity>): List<Long>
}
