package io.github.leand12.grocy.client.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.Recipes
import io.github.leand12.grocy.recipes.RecipeSummaryDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface RecipesUi {
    data object Loading : RecipesUi
    data object Offline : RecipesUi
    data object Failed : RecipesUi

    /** [archived]: a lista traz também as arquivadas, que só se mostram para as reativar. */
    data class Loaded(val recipes: List<RecipeSummaryDto>, val archived: Boolean) : RecipesUi
}

/** As receitas (docs/fluxos.md, percurso 5), cada uma com quantos ingredientes faltam. Precisam de rede. */
class RecipesViewModel(private val recipes: Recipes, private val connectivity: Connectivity) : ViewModel() {
    private val fetched = MutableStateFlow<RecipesUi>(RecipesUi.Loading)
    private val archived = MutableStateFlow(false)

    val state: StateFlow<RecipesUi> = combine(fetched, connectivity.online) { fetched, online ->
        if (online) fetched else RecipesUi.Offline
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipesUi.Loading)

    init {
        viewModelScope.launch { connectivity.online.collect { if (it) refresh() } }
        viewModelScope.launch { recipes.edits.drop(1).collect { refresh() } }
    }

    fun showArchived(show: Boolean) {
        archived.value = show
        refresh()
    }

    /** Ao abrir o separador: o stock pode ter mudado, e com ele o que falta. */
    fun refresh() {
        if (!connectivity.online.value) return
        val withArchived = archived.value
        viewModelScope.launch {
            fetched.value = try {
                RecipesUi.Loaded(recipes.list(withArchived), withArchived)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (fetched.value is RecipesUi.Loaded) fetched.value else RecipesUi.Failed
            }
        }
    }
}
