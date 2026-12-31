package io.github.leand12.grocy.client.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.DoneMeal
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.Plan
import io.github.leand12.grocy.client.data.PlanDays
import io.github.leand12.grocy.client.data.RecipeSection
import io.github.leand12.grocy.client.data.Sync
import io.github.leand12.grocy.client.data.doneMeal
import io.github.leand12.grocy.client.data.isActiveOn
import io.github.leand12.grocy.client.data.weekOf
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.plan_reverted
import io.github.leand12.grocy.client.resources.plan_save_failed
import io.github.leand12.grocy.client.resources.plan_saved_day
import io.github.leand12.grocy.client.resources.plan_skipped
import io.github.leand12.grocy.client.ui.PullRefresh
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.plan.MealEntryInput
import io.github.leand12.grocy.plan.RotationSummaryDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.StringResource

/** A segunda-feira da semana de [date]: o plano mostra a semana de segunda a domingo. */
fun mondayOf(date: LocalDate): LocalDate = date.minus(DatePeriod(days = date.dayOfWeek.isoDayNumber - 1))

/**
 * Uma refeição num dia. [source] é `override` (alterada só neste dia; sem entradas, saltada),
 * `rotation`, ou null se não há nada planeado.
 */
/** [done]: quem cozinhou para ela, se já foi feita. */
data class DayMeal(val slotId: String, val slot: String, val entries: List<MealEntryLine>, val source: String?, val done: DoneMeal? = null) {
    val skipped: Boolean get() = source == "override" && entries.isEmpty()
}

data class PlanDay(val date: LocalDate, val isToday: Boolean, val meals: List<DayMeal>)

/** A semana: os sete dias e, se houver, a rotação dessa semana e a letra da semana do ciclo. */
data class PlanWeek(val monday: LocalDate, val days: List<PlanDay>, val rotation: String?, val week: Int?)

sealed interface WeekState {
    data object Loading : WeekState
    data object Failed : WeekState
    data class Loaded(val week: PlanWeek) : WeekState
}

data class PlanUi(
    val online: Boolean = true,
    /** A casa ainda não tem refeições do dia. */
    val noSlots: Boolean = false,
    val thisMonday: LocalDate = mondayOf(today()),
    val weeks: Map<LocalDate, WeekState> = emptyMap(),
    val rotations: List<RotationSummaryDto> = emptyList(),
    val recipes: List<RecipeSection> = emptyList(),
    val busy: Boolean = false,
)

private sealed interface Fetched {
    data object Loading : Fetched
    data object Failed : Fetched
    data class Done(val days: PlanDays) : Fetched
}

/**
 * O Plano (docs/fluxos.md, percurso 6): a semana resolvida, de segunda a domingo, e as alterações
 * só num dia. Precisa de rede. As semanas leem-se à medida que se desliza.
 */
class PlanViewModel(private val plan: Plan, store: HouseStore, private val connectivity: Connectivity, sync: Sync) : ViewModel() {
    private val fetched = MutableStateFlow<Map<LocalDate, Fetched>>(emptyMap())
    private val rotations = MutableStateFlow<List<RotationSummaryDto>>(emptyList())
    private val recipes = MutableStateFlow<List<RecipeSection>>(emptyList())
    private val slots = MutableStateFlow<List<NamedItemDto>?>(null)
    private val busyState = MutableStateFlow(false)

    /** Um pedido a correr, lido sem atraso: os painéis que o mandaram fecham quando acaba (docs/fluxos.md, Esperar pela rede). */
    val busy: StateFlow<Boolean> = busyState.asStateFlow()
    private val messages = Channel<StringResource>(Channel.BUFFERED)
    val events = messages.receiveAsFlow()
    val pullRefresh = PullRefresh(sync, viewModelScope) { reloadAll() }

    val state: StateFlow<PlanUi> = combine(
        combine(store.house, connectivity.online, busy) { house, online, busy -> Triple(house, online, busy) },
        fetched,
        rotations,
        recipes,
        slots,
    ) { (house, online, busy), fetched, rotations, recipes, slots ->
        val todayDate = today()
        PlanUi(
            online = online,
            noSlots = slots?.isEmpty() == true,
            thisMonday = mondayOf(todayDate),
            weeks = fetched.mapValues { (monday, week) ->
                when (week) {
                    Fetched.Loading -> WeekState.Loading
                    Fetched.Failed -> WeekState.Failed
                    is Fetched.Done -> {
                        val rotation = rotations.firstOrNull { it.isActiveOn(monday) }
                        WeekState.Loaded(
                            PlanWeek(
                                monday = monday,
                                days = (0..6).map { offset ->
                                    val date = monday.plus(DatePeriod(days = offset))
                                    val cells = week.days.cells.filter { it.date == date.toString() }
                                    PlanDay(
                                        date = date,
                                        isToday = date == todayDate,
                                        meals = week.days.slots.map { slot ->
                                            val cell = cells.firstOrNull { it.slotId == slot.id }
                                            val entries = house?.entryLines(cell?.entries.orEmpty(), week.days.recipes).orEmpty()
                                            DayMeal(slot.id, slot.name, entries, cell?.source, house?.doneMeal(cell?.done, plan.me))
                                        },
                                    )
                                },
                                rotation = rotation?.name,
                                week = rotation?.weekOf(monday),
                            ),
                        )
                    }
                }
            },
            rotations = rotations,
            recipes = recipes,
            busy = busy,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlanUi())

    /** Lê a semana de [monday], se ainda não foi lida. */
    fun load(monday: LocalDate) {
        if (fetched.value[monday] is Fetched.Done || fetched.value[monday] == Fetched.Loading) return
        fetch(monday)
    }

    /** Ao voltar ao separador ou à app, ou depois de mudar a rotação: tudo pode ter mudado. */
    fun reload() {
        viewModelScope.launch { reloadAll() }
    }

    /** Lê outra vez as rotações e as semanas já lidas, e espera por elas. */
    private suspend fun reloadAll() {
        if (!connectivity.online.value) return
        coroutineScope {
            launch {
                try {
                    rotations.value = plan.rotations()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
            // Cada semana já traz as refeições do dia. A primeira pode estar a ser lida pelo pager.
            fetched.value.filterValues { it !is Fetched.Loading }.keys.forEach { fetch(it, this) }
        }
    }

    /** As receitas para escolher, lidas ao abrir o painel. */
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

    fun rotationOn(date: LocalDate): RotationSummaryDto? = rotations.value.firstOrNull { it.isActiveOn(date) }

    fun changeDay(date: LocalDate, slotId: String, entries: List<MealEntryInput>) =
        save(date, Res.string.plan_saved_day) { plan.changeDay(date, slotId, entries) }

    /** Saltar só neste dia (jantar fora): uma alteração pontual sem entradas. */
    fun skip(date: LocalDate, slotId: String) = save(date, Res.string.plan_skipped) { plan.changeDay(date, slotId, emptyList()) }

    fun backToRotation(date: LocalDate, slotId: String) = save(date, Res.string.plan_reverted) { plan.backToRotation(date, slotId) }

    private fun save(date: LocalDate, done: StringResource, block: suspend () -> Unit) {
        if (busyState.value) return
        busyState.value = true
        viewModelScope.launch {
            val message = try {
                block()
                fetch(mondayOf(date))
                done
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Res.string.plan_save_failed
            } finally {
                busyState.value = false
            }
            messages.send(message)
        }
    }

    private fun fetch(monday: LocalDate, scope: CoroutineScope = viewModelScope) {
        // Uma semana já lida continua à vista enquanto se lê outra vez.
        if (fetched.value[monday] !is Fetched.Done) fetched.update { it + (monday to Fetched.Loading) }
        scope.launch {
            val result = try {
                val days = plan.days(monday, monday.plus(DatePeriod(days = 6)))
                slots.value = days.slots
                Fetched.Done(days)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fetched.value[monday] as? Fetched.Done ?: Fetched.Failed
            }
            fetched.update { it + (monday to result) }
        }
    }
}
