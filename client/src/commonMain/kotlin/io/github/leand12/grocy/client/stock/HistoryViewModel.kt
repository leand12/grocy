package io.github.leand12.grocy.client.stock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.Stock
import io.github.leand12.grocy.stock.BatchDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryUi(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val batches: List<BatchDto> = emptyList(),
    /** O nome das receitas cozinhadas, pelo id. */
    val recipes: Map<String, String> = emptyMap(),
    val online: Boolean = true,
    val busy: Boolean = false,
)

private data class Loaded(val loading: Boolean = true, val failed: Boolean = false, val batches: List<BatchDto> = emptyList(), val recipes: Map<String, String> = emptyMap())

/** O histórico (docs/stock.md, Desfazer): o que se fez ao stock, de quem foi, e desfazer. Precisa de rede. */
class HistoryViewModel(private val stock: Stock, connectivity: Connectivity) : ViewModel() {
    private val loaded = MutableStateFlow(Loaded())
    val actions = StockActions(stock, viewModelScope, afterChange = { load() })

    val state: StateFlow<HistoryUi> = combine(loaded, connectivity.online, actions.busy) { loaded, online, busy ->
        HistoryUi(loaded.loading, loaded.failed, loaded.batches, loaded.recipes, online, busy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUi())

    init {
        viewModelScope.launch { load() }
    }

    fun retry() {
        loaded.value = loaded.value.copy(loading = true, failed = false)
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        loaded.value = try {
            val batches = stock.history()
            val recipes = if (batches.any { it.recipeId != null }) stock.recipeNames() else emptyMap()
            Loaded(loading = false, batches = batches, recipes = recipes)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            loaded.value.copy(loading = false, failed = true)
        }
    }
}
