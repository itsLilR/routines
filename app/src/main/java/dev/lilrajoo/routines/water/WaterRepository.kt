package dev.lilrajoo.routines.water

import dev.lilrajoo.routines.data.DrinkDao
import dev.lilrajoo.routines.data.DrinkEntity
import dev.lilrajoo.routines.data.WaterState
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class WaterRepository(
    private val dao: DrinkDao,
    private val state: WaterState,
    private val clock: () -> ZonedDateTime,
    private val onChanged: suspend () -> Unit = {},
    private val onLogged: suspend () -> Unit = {},
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    /** Logs a drink now; every call is a separate drink, even within the same minute. */
    suspend fun logDrink(ml: Int): Long {
        val now = clock()
        val millis = now.toInstant().toEpochMilli()
        val id = dao.insert(DrinkEntity(timestampMillis = millis, ml = ml))
        state.setLastWaterEvent(millis)
        onChanged()
        onLogged()
        return id
    }

    /**
     * Logs a drink you forgot, at an earlier time. It moves the reminder clock only when it is newer than the
     * last drink or reminder, and it does not clear a showing reminder.
     */
    suspend fun logDrinkAt(ml: Int, at: ZonedDateTime): Long {
        val millis = at.toInstant().toEpochMilli()
        require(millis <= clock().toInstant().toEpochMilli()) { "a drink cannot be in the future" }
        val id = dao.insert(DrinkEntity(timestampMillis = millis, ml = ml))
        moveLastEventTo(millis)
        onChanged()
        return id
    }

    /** Changes a logged drink's amount or time. */
    suspend fun edit(id: Long, ml: Int, at: ZonedDateTime) {
        val millis = at.toInstant().toEpochMilli()
        require(millis <= clock().toInstant().toEpochMilli()) { "a drink cannot be in the future" }
        dao.update(id, ml, millis)
        moveLastEventTo(millis)
        onChanged()
    }

    private suspend fun moveLastEventTo(millis: Long) {
        val last = state.lastWaterEvent()
        if (last == null || millis > last) state.setLastWaterEvent(millis)
    }

    /** Re-queries at each local midnight, so a long-lived collector never keeps showing yesterday. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun todayDrinks(): Flow<List<DrinkEntity>> = dayBounds().flatMapLatest { (start, end) ->
        dao.observeDrinksBetween(start, end)
    }

    /** Emits today's bounds now and the next day's bounds at each following midnight. */
    private fun dayBounds(): Flow<Pair<Long, Long>> = flow {
        while (true) {
            val bounds = todayBounds()
            emit(bounds)
            pause((bounds.second - clock().toInstant().toEpochMilli()).coerceAtLeast(1))
        }
    }

    /** Drinks in [start, end) epoch millis, kept current. */
    fun drinksBetween(start: Long, end: Long): Flow<List<DrinkEntity>> = dao.observeDrinksBetween(start, end)

    fun todayTotalMl(): Flow<Int> = todayDrinks().map { list -> list.sumOf { it.ml } }

    suspend fun todayTotalMlNow(): Int {
        val (start, end) = todayBounds()
        return dao.drinksBetween(start, end).sumOf { it.ml }
    }

    suspend fun undo(id: Long) {
        dao.deleteById(id)
        onChanged()
    }

    /** Deletes every drink logged today. */
    suspend fun resetToday() {
        val (start, end) = todayBounds()
        dao.deleteBetween(start, end)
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
