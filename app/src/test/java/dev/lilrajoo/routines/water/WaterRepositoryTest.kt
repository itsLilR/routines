package dev.lilrajoo.routines.water

import dev.lilrajoo.routines.data.DrinkDao
import dev.lilrajoo.routines.data.DrinkEntity
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private class FakeDrinkDao : DrinkDao {
    private val rows = MutableStateFlow<List<DrinkEntity>>(emptyList())
    private var nextId = 1L

    override suspend fun insert(drink: DrinkEntity): Long {
        val id = nextId++
        rows.value = rows.value + drink.copy(id = id)
        return id
    }

    override suspend fun drinksBetween(start: Long, end: Long): List<DrinkEntity> = between(rows.value, start, end)

    override fun observeDrinksBetween(start: Long, end: Long): Flow<List<DrinkEntity>> =
        rows.map { between(it, start, end) }

    override suspend fun deleteBetween(start: Long, end: Long) {
        rows.value = rows.value.filterNot { it.timestampMillis >= start && it.timestampMillis < end }
    }

    override suspend fun deleteById(id: Long) {
        rows.value = rows.value.filter { it.id != id }
    }

    override suspend fun update(id: Long, ml: Int, timestampMillis: Long) {
        rows.value = rows.value.map { if (it.id == id) it.copy(ml = ml, timestampMillis = timestampMillis) else it }
    }

    private fun between(all: List<DrinkEntity>, start: Long, end: Long) =
        all.filter { it.timestampMillis >= start && it.timestampMillis < end }.sortedBy { it.timestampMillis }
}

private class FakeWaterState : dev.lilrajoo.routines.data.WaterState {
    var last: Long? = null
    override suspend fun setLastWaterEvent(millis: Long) {
        last = millis
    }

    override suspend fun lastWaterEvent(): Long? = last
}

class WaterRepositoryTest {
    private val zone = ZoneId.of("Europe/London")
    private var now = ZonedDateTime.of(2026, 12, 13, 14, 30, 0, 0, zone)
    private val dao = FakeDrinkDao()
    private val state = FakeWaterState()
    private var changed = 0
    private var logged = 0
    private val repo = WaterRepository(dao, state, { now }, { changed++ }, onLogged = { logged++ })

    @Test
    fun `today total sums only drinks since local midnight`() = runTest {
        dao.insert(DrinkEntity(timestampMillis = now.toLocalDate().atStartOfDay(zone).minusMinutes(1).toInstant().toEpochMilli(), ml = 500))
        now = now.toLocalDate().atStartOfDay(zone).plusMinutes(5)
        repo.logDrink(250)
        now = now.plusHours(10)
        repo.logDrink(500)
        dao.insert(DrinkEntity(timestampMillis = now.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), ml = 300))
        assertEquals(750, repo.todayTotalMl().first())
        assertEquals(2, repo.todayDrinks().first().size)
    }

    @Test
    fun `logDrink updates lastWaterEvent`() = runTest {
        repo.logDrink(250)
        assertEquals(now.toInstant().toEpochMilli(), state.last)
        assertEquals(1, changed)
    }

    @Test
    fun `undo removes drink from total`() = runTest {
        val id = repo.logDrink(250)
        repo.logDrink(500)
        repo.undo(id)
        assertEquals(500, repo.todayTotalMl().first())
        assertEquals(3, changed)
    }

    @Test
    fun `resetToday clears only today's drinks`() = runTest {
        val yesterday = now.minusDays(1).toInstant().toEpochMilli()
        dao.insert(DrinkEntity(timestampMillis = yesterday, ml = 400))
        repo.logDrink(250)
        repo.logDrink(500)
        repo.resetToday()
        assertEquals(0, repo.todayTotalMl().first())
        assertEquals(1, dao.drinksBetween(0, Long.MAX_VALUE).size)
        assertEquals(3, changed)
    }

    @Test
    fun `two logs at the same minute count twice`() = runTest {
        repo.logDrink(250)
        repo.logDrink(250)
        assertEquals(500, repo.todayTotalMl().first())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `total resets when a live collector crosses midnight`() = runTest(UnconfinedTestDispatcher()) {
        val start = ZonedDateTime.of(2026, 12, 13, 23, 50, 0, 0, zone)
        val liveRepo = WaterRepository(dao, state, { start.plusNanos(testScheduler.currentTime * 1_000_000) })
        liveRepo.logDrink(250)
        val seen = mutableListOf<Int>()
        val job = launch { liveRepo.todayTotalMl().collect { seen += it } }
        assertEquals(listOf(250), seen)
        advanceTimeBy(11 * 60_000L)
        assertEquals(0, seen.last())
        job.cancel()
    }

    @Test
    fun `logDrink calls onLogged but undo does not`() = runTest {
        val id = repo.logDrink(250)
        assertEquals(1, logged)
        repo.undo(id)
        assertEquals(1, logged)
    }

    @Test
    fun `a forgotten drink counts for its day without clearing the reminder`() = runTest {
        repo.logDrinkAt(300, now.minusHours(3))
        assertEquals(300, repo.todayTotalMl().first())
        assertEquals(0, logged)
        assertEquals(1, changed)
    }

    @Test
    fun `an older forgotten drink does not move the reminder clock back`() = runTest {
        repo.logDrink(250)
        repo.logDrinkAt(300, now.minusHours(2))
        assertEquals(now.toInstant().toEpochMilli(), state.last)
    }

    @Test
    fun `a forgotten drink newer than the last event moves the reminder clock`() = runTest {
        state.last = now.minusHours(3).toInstant().toEpochMilli()
        repo.logDrinkAt(300, now.minusHours(1))
        assertEquals(now.minusHours(1).toInstant().toEpochMilli(), state.last)
    }

    @Test
    fun `a drink in the future is refused`() = runTest {
        val e = runCatching { repo.logDrinkAt(300, now.plusMinutes(5)) }.exceptionOrNull()
        assertEquals(IllegalArgumentException::class, e?.let { it::class })
    }

    @Test
    fun `edit changes amount and moves a drink to yesterday`() = runTest {
        val id = repo.logDrink(250)
        repo.edit(id, 400, now.minusDays(1))
        assertEquals(0, repo.todayTotalMl().first())
        assertEquals(400, dao.drinksBetween(0, Long.MAX_VALUE).single().ml)
    }
}
