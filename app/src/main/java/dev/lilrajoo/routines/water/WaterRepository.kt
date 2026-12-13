package dev.lilrajoo.routines.water

import dev.lilrajoo.routines.data.DrinkDao
import dev.lilrajoo.routines.data.DrinkEntity
import dev.lilrajoo.routines.data.WaterState
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class WaterRepository(
    private val dao: DrinkDao,
    private val state: WaterState,
    private val clock: () -> ZonedDateTime,
    private val onChanged: suspend () -> Unit = {},
) {
    /** Logs a drink now; every call is a separate drink, even within the same minute. */
    suspend fun logDrink(ml: Int): Long {
        val now = clock()
        val millis = now.toInstant().toEpochMilli()
        val id = dao.insert(DrinkEntity(timestampMillis = millis, ml = ml))
        state.setLastWaterEvent(millis)
        onChanged()
        return id
    }

    fun todayDrinks(): Flow<List<DrinkEntity>> {
        val (start, end) = todayBounds()
        return dao.observeDrinksBetween(start, end)
    }

    fun todayTotalMl(): Flow<Int> = todayDrinks().map { list -> list.sumOf { it.ml } }

    suspend fun todayTotalMlNow(): Int {
        val (start, end) = todayBounds()
        return dao.drinksBetween(start, end).sumOf { it.ml }
    }

    suspend fun undo(id: Long) {
        dao.deleteById(id)
        onChanged()
    }

    /** Local midnight to the next local midnight, in the clock's zone. */
    private fun todayBounds(): Pair<Long, Long> {
        val day = clock().toLocalDate()
        val zone = clock().zone
        return day.atStartOfDay(zone).toInstant().toEpochMilli() to
            day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    }
}
