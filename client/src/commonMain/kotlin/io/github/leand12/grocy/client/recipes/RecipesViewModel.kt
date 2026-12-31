package io.github.leand12.grocy.client.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.DevicePreferences
import io.github.leand12.grocy.client.data.RecipeFilter
import io.github.leand12.grocy.client.data.RecipeSection
import io.github.leand12.grocy.client.data.Recipes
import io.github.leand12.grocy.client.data.Sync
import io.github.leand12.grocy.client.data.recipeSections
import io.github.leand12.grocy.client.ui.PullRefresh
import io.github.leand12.grocy.recipes.RecipeSummaryDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Como se veem as receitas: cartões com a fotografia, ou linhas, que mostram mais de cada vez. */
enum class RecipeView { Grid, List }

sealed interface RecipesUi {
    data object Loading : RecipesUi
    data object Offline : RecipesUi
    data object Failed : RecipesUi

    /**
     * [sections]: as receitas que os filtros deixam, por categoria. [archived]: a lista traz também as arquivadas, que só
     * se mostram para as reativar. [empty]: a casa ainda não tem receitas.
     */
    data class Loaded(val sections: List<RecipeSection>, val filter: RecipeFilter, val archived: Boolean, val empty: Boolean) : RecipesUi
}

private class Fetched(val recipes: List<RecipeSummaryDto>, val categories: List<NamedItemDto>, val archived: Boolean)

/**
 * As receitas (docs/fluxos.md, percurso 5), por categoria, cada uma com quantos ingredientes faltam. Precisam de rede.
 * A pesquisa e os filtros fazem-se aqui, sobre a lista lida; a vista (grelha ou lista) é uma preferência do aparelho.
 */
class RecipesViewModel(
    private val recipes: Recipes,
    private val connectivity: Connectivity,
    private val preferences: DevicePreferences,
    sync: Sync,
) : ViewModel() {
    private val fetched = MutableStateFlow<Fetched?>(null)
    private val failed = MutableStateFlow(false)
    private val filter = MutableStateFlow(RecipeFilter())
    private val archived = MutableStateFlow(false)
    private val retries = MutableStateFlow(0)
    private val viewMode = MutableStateFlow(RecipeView.Grid)
    val pullRefresh = PullRefresh(sync, viewModelScope) { read(archived.value) }

    val view: StateFlow<RecipeView> = viewMode

    val state: StateFlow<RecipesUi> = combine(fetched, failed, filter, connectivity.online) { fetched, failed, filter, online ->
        when {
            !online -> RecipesUi.Offline
            fetched != null -> RecipesUi.Loaded(
                recipeSections(fetched.recipes, fetched.categories, filter),
                filter,
                fetched.archived,
                empty = fetched.recipes.isEmpty() && !fetched.archived,
            )
            failed -> RecipesUi.Failed
            else -> RecipesUi.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipesUi.Loading)

    init {
        viewModelScope.launch {
            val saved = preferences.get(VIEW_KEY)
            RecipeView.entries.firstOrNull { it.name == saved }?.let { viewMode.value = it }
        }
    }

    fun setQuery(text: String) = filter.update { it.copy(query = text) }

    fun toggleReady() = filter.update { it.copy(ready = !it.ready) }

    fun toggleQuick() = filter.update { it.copy(quick = !it.quick) }

    fun showArchived(show: Boolean) {
        archived.value = show
    }

    /** Muda entre a grelha e a lista, e guarda a escolha neste aparelho. */
    fun toggleView() {
        val next = if (viewMode.value == RecipeView.Grid) RecipeView.List else RecipeView.Grid
        viewMode.value = next
        viewModelScope.launch { preferences.set(VIEW_KEY, next.name) }
    }

    fun retry() {
        retries.value++
    }

    /** Só lê enquanto o separador está à vista. Uma leitura nova cancela a anterior. */
    suspend fun watchRecipes() {
        combine(connectivity.online, archived, recipes.edits, retries) { online, archived, _, _ ->
            if (online) archived else null
        }.collectLatest { withArchived -> if (withArchived != null) read(withArchived) }
    }

    private suspend fun read(withArchived: Boolean) {
        failed.value = false
        try {
            fetched.value = coroutineScope {
                val categories = async { recipes.categories() }
                Fetched(recipes.list(withArchived), categories.await(), withArchived)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Se já havia uma lista, fica a que havia.
            failed.value = fetched.value == null
        }
    }

    private companion object {
        const val VIEW_KEY = "recipes.view"
    }
}
