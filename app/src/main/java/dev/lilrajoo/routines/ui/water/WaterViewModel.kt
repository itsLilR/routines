package dev.lilrajoo.routines.ui.water

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.data.DrinkEntity
import dev.lilrajoo.routines.water.WaterRepository
import dev.lilrajoo.routines.water.DayTotal
import dev.lilrajoo.routines.water.WaterStats
import dev.lilrajoo.routines.water.WeekAverage
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WaterUiState(
    val totalMl: Int = 0,
    val goalMl: Int = 2500,
    val quickAmountsMl: List<Int> = emptyList(),
    val drinks: List<DrinkEntity> = emptyList(),
)

data class WaterHistory(
    val daily: List<DayTotal> = emptyList(),
    val weekly: List<WeekAverage> = emptyList(),
    val month: YearMonth = YearMonth.now(),
    val canGoForward: Boolean = false,
    val goalMl: Int = 2500,
    /** Every drink in the charts' range, for the day details under the chart. */
    val drinks: List<DrinkEntity> = emptyList(),
)

class WaterViewModel(private val container: AppContainer) : ViewModel() {
    private val repository: WaterRepository = container.waterRepository

    val state: StateFlow<WaterUiState> = combine(
        repository.todayTotalMl(),
        container.settings.goalMl,
        container.settings.quickAmountsMl,
        repository.todayDrinks(),
    ) { total, goal, amounts, drinks ->
        WaterUiState(total, goal, amounts, drinks)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WaterUiState())

    /** Month shown by the weekly chart; starts at the current month. */
    val month = MutableStateFlow(YearMonth.now())

    @OptIn(ExperimentalCoroutinesApi::class)
    val history: StateFlow<WaterHistory> = month.flatMapLatest { m ->
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val (from, to) = WaterStats.rangeMillis(today, m, zone)
        repository.drinksBetween(from, to).let { drinks ->
            combine(drinks, container.settings.goalMl) { list, goal ->
                WaterHistory(
                    daily = WaterStats.dailyTotals(list, today, zone),
                    weekly = WaterStats.weeklyAverages(list, m, today, zone),
                    month = m,
                    canGoForward = m < YearMonth.from(today),
                    goalMl = goal,
                    drinks = list,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WaterHistory())

    /** Streak over the last year of drinks; refreshed whenever drinks or the goal change. */
    val streak: StateFlow<dev.lilrajoo.routines.water.Streak> = run {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val from = today.minusDays(400).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        combine(repository.drinksBetween(from, to), container.settings.goalMl) { list, goal ->
            WaterStats.streak(list, goal, today, zone)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), dev.lilrajoo.routines.water.Streak(0, false))

    val celebratedOn: StateFlow<String?> = container.settings.streakCelebratedOn
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "loading")

    fun markCelebrated() {
        viewModelScope.launch { container.settings.setStreakCelebratedOn(LocalDate.now().toString()) }
    }

    fun shiftMonth(by: Long) {
        val next = month.value.plusMonths(by)
        if (next <= YearMonth.now()) month.value = next
    }

    fun log(ml: Int) {
        viewModelScope.launch { repository.logDrink(ml) }
    }

    fun logAt(ml: Int, at: java.time.ZonedDateTime) {
        viewModelScope.launch { runCatching { repository.logDrinkAt(ml, at) } }
    }

    fun edit(id: Long, ml: Int, at: java.time.ZonedDateTime) {
        viewModelScope.launch { runCatching { repository.edit(id, ml, at) } }
    }

    fun undo(id: Long) {
        viewModelScope.launch { repository.undo(id) }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = WaterViewModel(container) as T
    }
}
