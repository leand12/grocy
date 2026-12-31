package io.github.leand12.grocy.client.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.Plan
import io.github.leand12.grocy.client.data.RecipeSection
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.plan_saved_cell
import io.github.leand12.grocy.client.resources.rotation_saved
import io.github.leand12.grocy.plan.MealEntryInput
import io.github.leand12.grocy.plan.RotationDto
import io.github.leand12.grocy.plan.RotationInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/** Uma célula da rotação: a semana do ciclo (0 é a A), o dia ISO e a refeição. */
data class CellKey(val week: Int, val weekday: Int, val slotId: String)

data class RotationUi(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val online: Boolean = true,
    val rotation: RotationDto? = null,
    val week: Int = 0,
    val weekday: Int = 1,
    /** As refeições do dia escolhido, na semana escolhida. */
    val meals: List<DayMeal> = emptyList(),
    /** Para a grelha num ecrã largo: as refeições do dia e as entradas de todas as células. */
    val slots: List<NamedItemDto> = emptyList(),
    val cells: Map<CellKey, List<MealEntryLine>> = emptyMap(),
    val recipes: List<RecipeSection> = emptyList(),
    val busy: Boolean = false,
)

sealed interface RotationEvent {
    /** [arg] entra no texto: a letra da semana ("Mudado em todas as semanas A") ou o nome da rotação. */
    data class Message(val message: StringResource, val arg: String? = null) : RotationEvent
    data object Deleted : RotationEvent
}

private class Loaded(val rotation: RotationDto, val slots: List<NamedItemDto>, val names: Map<String, String>)

/**
 * Uma rotação (docs/fluxos.md, percurso 6): num ecrã estreito, um dia de cada vez, escolhendo a semana
 * do ciclo e o dia; num largo, a grelha toda. Cada refeição muda-se para todas as voltas do ciclo.
 */
class RotationViewModel(private val route: RotationRoute, private val plan: Plan, store: HouseStore, connectivity: Connectivity) : ViewModel() {
    private val loaded = MutableStateFlow<Loaded?>(null)
    private val failed = MutableStateFlow(false)
    private val position = MutableStateFlow(route.week to route.weekday)
    private val recipes = MutableStateFlow<List<RecipeSection>>(emptyList())
    private val busyState = MutableStateFlow(false)

    /** Um pedido a correr, lido sem atraso: os painéis que o mandaram fecham quando acaba (docs/fluxos.md, Esperar pela rede). */
    val busy: StateFlow<Boolean> = busyState.asStateFlow()
    private val eventChannel = Channel<RotationEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    val state: StateFlow<RotationUi> = combine(
        combine(loaded, failed) { l, f -> l to f },
        position,
        combine(store.house, connectivity.online) { h, o -> h to o },
        recipes,
        busy,
    ) { (loaded, failed), (week, weekday), (house, online), recipes, busy ->
        val meals = loaded?.slots?.map { slot ->
            val cell = loaded.rotation.cells.firstOrNull { it.week == week && it.weekday == weekday && it.slotId == slot.id }
            val entries = house?.entryLines(cell?.entries.orEmpty(), loaded.names).orEmpty()
            DayMeal(slot.id, slot.name, entries, if (entries.isEmpty()) null else "rotation")
        }.orEmpty()
        val cells = loaded?.let { l ->
            l.rotation.cells.associate { cell -> CellKey(cell.week, cell.weekday, cell.slotId) to house?.entryLines(cell.entries, l.names).orEmpty() }
        }.orEmpty()
        RotationUi(loaded == null && !failed, failed, online, loaded?.rotation, week, weekday, meals, loaded?.slots.orEmpty(), cells, recipes, busy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RotationUi())

    init {
        load()
    }

    fun load() {
        failed.value = false
        viewModelScope.launch {
            try {
                loaded.value = Loaded(plan.rotation(route.id), plan.slots(), plan.recipeNames())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed.value = true
            }
        }
    }

    fun select(week: Int = position.value.first, weekday: Int = position.value.second) {
        position.value = week to weekday
    }

    fun loadRecipes() {
        viewModelScope.launch {
            try {
                recipes.value = plan.recipes()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    /** Muda a refeição do dia e da semana escolhidos, em todas as voltas do ciclo; sem entradas, fica vazia. */
    fun changeCell(slotId: String, entries: List<MealEntryInput>) {
        val (week, weekday) = position.value
        act {
            val cell = plan.changeCell(route.id, week, weekday, slotId, entries)
            loaded.update { current ->
                current?.let {
                    val others = it.rotation.cells.filterNot { c -> c.week == week && c.weekday == weekday && c.slotId == slotId }
                    // A receita escolhida vem da lista do painel: o nome já cá está.
                    Loaded(it.rotation.copy(cells = others + cell), it.slots, it.names + recipes.value.flatMap { s -> s.recipes }.associate { r -> r.id to r.name })
                }
            }
            RotationEvent.Message(Res.string.plan_saved_cell, weekLetter(week))
        }
    }

    fun update(input: RotationInput) = act {
        val rotation = plan.updateRotation(route.id, input)
        loaded.update { it?.let { l -> Loaded(rotation, l.slots, l.names) } }
        // Com menos semanas, a escolhida pode ter deixado de existir.
        if (position.value.first >= rotation.weekCount) select(week = 0)
        RotationEvent.Message(Res.string.rotation_saved, rotation.name)
    }

    fun delete() = act {
        plan.deleteRotation(route.id)
        RotationEvent.Deleted
    }

    private fun act(block: suspend () -> RotationEvent?) {
        if (busyState.value) return
        busyState.value = true
        viewModelScope.launch {
            val event = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RotationEvent.Message(rotationError(e))
            } finally {
                busyState.value = false
            }
            event?.let { eventChannel.send(it) }
        }
    }
}
