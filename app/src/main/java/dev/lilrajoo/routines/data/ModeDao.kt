package dev.lilrajoo.routines.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ModeDao {
    @Query("SELECT * FROM modes ORDER BY sortOrder, id")
    fun observeModes(): Flow<List<ModeEntity>>

    @Query("SELECT * FROM modes ORDER BY sortOrder, id")
    suspend fun modes(): List<ModeEntity>

    @Query("SELECT * FROM modes WHERE id = :id")
    suspend fun byId(id: Long): ModeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(mode: ModeEntity): Long

    @Query("DELETE FROM modes WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM modes")
    suspend fun deleteAll()

    @Query("SELECT * FROM active_mode WHERE slot = 0")
    suspend fun active(): ActiveModeEntity?

    @Query("SELECT * FROM active_mode WHERE slot = 0")
    fun observeActive(): Flow<ActiveModeEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setActive(active: ActiveModeEntity)

    @Query("DELETE FROM active_mode")
    suspend fun clearActive()
}
