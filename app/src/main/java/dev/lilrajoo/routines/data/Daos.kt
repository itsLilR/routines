package dev.lilrajoo.routines.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules ORDER BY id")
    fun observeAll(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules ORDER BY id")
    suspend fun all(): List<RuleEntity>

    @Query("SELECT * FROM rules WHERE enabled = 1 ORDER BY id")
    suspend fun enabled(): List<RuleEntity>

    @Query("SELECT * FROM rules WHERE id = :id")
    suspend fun byId(id: Long): RuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: RuleEntity): Long

    @Query("UPDATE rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("SELECT * FROM rules WHERE kind = :kind ORDER BY id")
    fun observeByKind(kind: String): Flow<List<RuleEntity>>

    @Query("UPDATE rules SET lastRunMillis = :millis, lastRunOk = :ok WHERE id = :id")
    suspend fun setLastRun(id: Long, millis: Long, ok: Boolean)

    @Delete
    suspend fun delete(rule: RuleEntity)

    @Query("DELETE FROM rules")
    suspend fun deleteAll()
}

@Dao
interface PlaceDao {
    @Query("SELECT * FROM places ORDER BY name")
    fun observePlaces(): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM places ORDER BY name")
    suspend fun places(): List<PlaceEntity>

    @Query("SELECT * FROM areas ORDER BY id")
    fun observeAreas(): Flow<List<AreaEntity>>

    @Query("SELECT * FROM areas ORDER BY id")
    suspend fun areas(): List<AreaEntity>

    @Query("SELECT * FROM areas WHERE placeId = :placeId ORDER BY id")
    suspend fun areasOf(placeId: Long): List<AreaEntity>

    @Insert
    suspend fun insertPlace(place: PlaceEntity): Long

    @Update
    suspend fun updatePlace(place: PlaceEntity)

    @Delete
    suspend fun deletePlace(place: PlaceEntity)

    /** Areas go with their places (cascade). */
    @Query("DELETE FROM places")
    suspend fun deleteAllPlaces()

    @Query("DELETE FROM areas")
    suspend fun deleteAllAreas()

    @Insert
    suspend fun insertArea(area: AreaEntity): Long

    @Update
    suspend fun updateArea(area: AreaEntity)

    @Delete
    suspend fun deleteArea(area: AreaEntity)
}

@Dao
interface DrinkDao {
    @Insert
    suspend fun insert(drink: DrinkEntity): Long

    @Query("SELECT * FROM drinks WHERE timestampMillis >= :start AND timestampMillis < :end ORDER BY timestampMillis")
    suspend fun drinksBetween(start: Long, end: Long): List<DrinkEntity>

    @Query("SELECT * FROM drinks WHERE timestampMillis >= :start AND timestampMillis < :end ORDER BY timestampMillis")
    fun observeDrinksBetween(start: Long, end: Long): Flow<List<DrinkEntity>>

    @Query("DELETE FROM drinks WHERE timestampMillis >= :start AND timestampMillis < :end")
    suspend fun deleteBetween(start: Long, end: Long)

    @Query("DELETE FROM drinks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE drinks SET ml = :ml, timestampMillis = :timestampMillis WHERE id = :id")
    suspend fun update(id: Long, ml: Int, timestampMillis: Long)
}

@Dao
interface LogDao {
    @Insert
    suspend fun insert(entry: LogEntity): Long

    @Query("SELECT * FROM log ORDER BY timestampMillis DESC, id DESC")
    fun observeAll(): Flow<List<LogEntity>>

    @Query("SELECT * FROM log ORDER BY timestampMillis DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<LogEntity>>

    @Query("DELETE FROM log")
    suspend fun clear()
}
