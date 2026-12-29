package dev.wafiul.kasa.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import dev.wafiul.kasa.data.local.entity.UnparsedLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UnparsedLogDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: UnparsedLogEntity): Long

    @Update
    suspend fun update(entity: UnparsedLogEntity)

    @Query("SELECT * FROM unparsed_logs WHERE isResolved = 0 ORDER BY postedAt DESC")
    fun observeUnresolved(): Flow<List<UnparsedLogEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM unparsed_logs WHERE sourceNotificationKey = :key)")
    suspend fun existsByNotificationKey(key: String): Boolean

    @Query("""UPDATE unparsed_logs
        SET rawText = NULL
        WHERE postedAt < :cutoff AND rawText IS NOT NULL""")
    suspend fun purgeRawTextBefore(cutoff: Long): Int
}
