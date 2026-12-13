package dev.lilrajoo.routines.ui.water

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.data.DrinkEntity
import dev.lilrajoo.routines.water.WaterRepository
import kotlinx.coroutines.flow.SharingStarted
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

    fun log(ml: Int) {
        viewModelScope.launch { repository.logDrink(ml) }
    }

    fun undo(id: Long) {
        viewModelScope.launch { repository.undo(id) }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = WaterViewModel(container) as T
    }
}
