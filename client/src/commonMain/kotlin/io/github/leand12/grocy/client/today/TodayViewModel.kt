package io.github.leand12.grocy.client.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.OpeningPreview
import io.github.leand12.grocy.client.data.openingPreview
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.DoneMeal
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.MealRef
import io.github.leand12.grocy.client.data.Plan
import io.github.leand12.grocy.client.data.PlanDays
import io.github.leand12.grocy.client.data.ShoppingLists
import io.github.leand12.grocy.client.data.Stock
import io.github.leand12.grocy.client.data.Sync
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.attention
import io.github.leand12.grocy.client.data.byPresence
import io.github.leand12.grocy.client.data.cutsInUnits
import io.github.leand12.grocy.client.data.doneMeal
import io.github.leand12.grocy.client.data.isFrozen
import io.github.leand12.grocy.client.data.isOpen
import io.github.leand12.grocy.client.data.openInput
import io.github.leand12.grocy.client.data.openUnit
import io.github.leand12.grocy.client.data.opens
import io.github.leand12.grocy.client.data.quantity
import io.github.leand12.grocy.client.data.quickAmount
import io.github.leand12.grocy.client.data.Recheck
import io.github.leand12.grocy.client.data.recheck
import io.github.leand12.grocy.client.data.recheckInput
import io.github.leand12.grocy.client.data.total
import io.github.leand12.grocy.client.plan.MealEntryLine
import io.github.leand12.grocy.client.plan.entryLines
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.stock_failed
import io.github.leand12.grocy.client.resources.stock_rechecked
import io.github.leand12.grocy.client.stock.Choice
import io.github.leand12.grocy.client.stock.StockActions
import io.github.leand12.grocy.client.stock.StockEvent
import io.github.leand12.grocy.client.stock.parse
import io.github.leand12.grocy.client.ui.PullRefresh
import io.github.leand12.grocy.client.ui.familyName
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.stock.ConsumeInput
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.LotPreservation
import io.github.leand12.grocy.client.stock.stockClock
import kotlin.time.Clock
import io.github.leand12.grocy.stock.OpenInput
import io.github.leand12.grocy.units.Quantity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

enum class AlertAction { Consume, Spoil, Recheck, Open }

/** Em que botão de um alerta se tocou: a chave da operação, para a roda aparecer só nele (docs/fluxos.md, Esperar pela rede). */
data class AlertTap(val lotId: String, val action: AlertAction)

/**
 * Um lote que pede atenção. [amount] null quer dizer "há" (por presença); [quick] é quanto o botão
 * de gastar gasta.
 */
data class LotAlert(
    val lotId: String,
    val productId: String,
    val name: String,
    /** Numa variedade, o nome da família, que vai antes do dela ("Iogurte › Natural"). */
    val family: String?,
    val amount: Amount?,
    val quick: Amount?,
    val opened: Boolean,
    /** O sítio do lote: `ambient`, `fridge` ou `freezer`. */
    val storage: String = Storage.AMBIENT,
    val dueDate: String?,
    val preservation: LotPreservation?,
    /** O que "Sim, está bom" faz neste lote; null se ele não estiver por verificar, ou se a resposta for outra. */
    val recheck: Recheck?,
    val presence: Boolean,
    /**
     * Um lote fechado abre-se aqui, com o painel de abrir (docs/fluxos.md, percurso 4): [opens] é o que se abre, fixo
     * (uma embalagem, 1 un), e null num lote solto ao peso, em que se diz quanto. Por presença, abre-se logo.
     */
    val canOpen: Boolean = false,
    val opens: Amount? = null,
    /** A unidade em que se escreve "Abri" e "Gastei" (House.openUnit). */
    val openUnit: UnitDto? = null,
    val openingPreview: OpeningPreview,
    /**
     * Gastar pergunta quanto, num lote sem código fechado: em [askUnit], a unidade em que o lote se mostra, a começar em
     * [askInitial] (1, se o produto se mostrar noutra unidade, como a cebola em unidades).
     */
    val asksAmount: Boolean = false,
    val askUnit: UnitDto? = null,
    val askInitial: String? = null,
)

/** Um produto que falta: abaixo do mínimo, ou de "manter sempre em casa" sem nenhum lote. */
data class MissingAlert(val productId: String, val name: String, val family: String?, val presence: Boolean, val has: Amount?, val minimum: Amount?, val onList: String?)

/** Uma refeição de hoje; sem entradas, foi saltada. [onlyToday]: uma alteração pontual, e não a rotação. */
/** Uma refeição de hoje; [meal] é para abrir a receita ligada a ela, e [done] diz quem a fez. */
data class MealLine(val slot: String, val entries: List<MealEntryLine>, val onlyToday: Boolean, val meal: MealRef, val done: DoneMeal?)

sealed interface MealsUi {
    data object Loading : MealsUi
    data object Offline : MealsUi
    data object Failed : MealsUi
    data class Loaded(val meals: List<MealLine>) : MealsUi
}

data class TodayUi(
    val loaded: Boolean = false,
    /** A casa ainda não tem produtos. */
    val empty: Boolean = false,
    val today: LocalDate? = null,
    val dueSoonDays: Int = 0,
    val expired: List<LotAlert> = emptyList(),
    val checks: List<LotAlert> = emptyList(),
    val dueSoon: List<LotAlert> = emptyList(),
    val missing: List<MissingAlert> = emptyList(),
    val meals: MealsUi = MealsUi.Loading,
    val lists: List<Choice> = emptyList(),
    val online: Boolean = true,
    val busy: Boolean = false,
)

private sealed interface Fetched {
    data object Loading : Fetched
    data object Failed : Fetched
    data class Done(val date: LocalDate, val meals: PlanDays) : Fetched
}

/** O "Hoje" (docs/fluxos.md, percurso 4): o que pede atenção, calculado dos lotes, e as refeições de hoje, que vêm do plano. */
class TodayViewModel(
    private val store: HouseStore,
    stock: Stock,
    private val lists: ShoppingLists,
    private val plan: Plan,
    private val connectivity: Connectivity,
    sync: Sync,
) : ViewModel() {
    val actions = StockActions(stock, viewModelScope)
    private val fetched = MutableStateFlow<Fetched>(Fetched.Loading)
    val pullRefresh = PullRefresh(sync, viewModelScope) { fetchMeals() }

    val state: StateFlow<TodayUi> = combine(store.house, connectivity.online, actions.busy, fetched, stockClock()) { house, online, busy, fetched, _ ->
        if (house == null) TodayUi() else build(house, online, busy, fetched)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUi())

    /** Uma leitura cada vez que o separador fica à vista e outra quando a rede volta, apenas enquanto está à vista. */
    suspend fun watchMeals() {
        connectivity.online.collectLatest { online -> if (online) fetchMeals() }
    }

    private suspend fun fetchMeals() {
        fetched.value = try {
            val date = today()
            Fetched.Done(date, plan.days(date, date))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Fetched.Failed
        }
    }

    /**
     * Gasta o que o botão diz, desse lote; por presença, acabou. Um lote sem código fechado pergunta quanto
     * ([consumeAmount]): sem quantidade, o servidor tirava-o todo.
     */
    fun consume(alert: LotAlert) {
        val lot = lot(alert) ?: return
        val qty = if (alert.presence) null else store.house.value?.let { house -> house.products[lot.productId]?.let { house.quickAmount(it, lot) } } ?: return
        actions.run(AlertTap(lot.id, AlertAction.Consume)) { consume(ConsumeInput(lot.productId, qty = qty?.toString(), lotId = lot.id)) }
    }

    /** Gasta [text] de um lote sem código fechado, na unidade em que ele se mostra. Devolve false se não for uma quantidade. */
    fun consumeAmount(alert: LotAlert, text: String): Boolean {
        val lot = lot(alert) ?: return true
        val value = parse(text)?.takeIf { it > Quantity.ZERO } ?: return false
        // Na cebola em unidades, o servidor corta: 0,5 un deixam a outra metade aberta.
        actions.run(AlertTap(lot.id, AlertAction.Consume)) { consume(ConsumeInput(lot.productId, qty = value.toString(), unitId = alert.askUnit?.id, lotId = lot.id)) }
        return true
    }

    /** "Sim, está bom" num lote por verificar: dispensa o lembrete que chegou ou confirma as condições. */
    fun recheck(alert: LotAlert) {
        val house = store.house.value ?: return
        val input = lot(alert)?.let { house.recheckInput(it, today()) } ?: return
        actions.save(Res.string.stock_rechecked, AlertTap(alert.lotId, AlertAction.Recheck)) { editLot(alert.lotId, input) }
    }

    /** Deita fora o lote inteiro: sem quantidade e com o lote, o servidor tira-o todo. */
    fun spoil(alert: LotAlert) {
        val lot = lot(alert) ?: return
        actions.run(AlertTap(lot.id, AlertAction.Spoil)) { consume(ConsumeInput(lot.productId, lotId = lot.id, spoiled = true)) }
    }

    /** Abre um lote por presença, que não tem quantidades. */
    fun open(alert: LotAlert) {
        val lot = lot(alert) ?: return
        actions.run(AlertTap(lot.id, AlertAction.Open)) { open(OpenInput(lot.productId, lotId = lot.id)) }
    }

    /**
     * Abre o lote e gasta logo parte do que se abriu, como na ficha (ProductViewModel.openWith). Devolve false se não for
     * uma quantidade, ou se se gastar mais do que se abre.
     */
    fun openWith(alert: LotAlert, opened: String, used: String, hours: Int?): Boolean {
        val lot = lot(alert) ?: return true
        val house = store.house.value ?: return true
        val product = house.products[lot.productId] ?: return true
        val openedValue = opened.ifBlank { null }?.let { parse(it) ?: return false }
        val usedValue = used.ifBlank { null }?.let { parse(it)?.takeIf { value -> value >= Quantity.ZERO } ?: return false }
        val input = house.openInput(product, lot, openedValue, usedValue, hours) ?: return false
        actions.run(AlertTap(lot.id, AlertAction.Open)) { open(input) }
        return true
    }

    fun putOnList(productId: String, listId: String) {
        val name = store.house.value?.shoppingLists?.get(listId)?.name ?: return
        viewModelScope.launch {
            val event = try {
                lists.addItem(listId, productId = productId)
                StockEvent.Listed(name)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                StockEvent.Failed(Res.string.stock_failed)
            }
            actions.send(event)
        }
    }

    private fun lot(alert: LotAlert): LotDto? = store.house.value?.lots?.get(alert.lotId)

    private fun build(house: House, online: Boolean, busy: Boolean, fetched: Fetched): TodayUi {
        val today = today()
        val now = Clock.System.now()
        val attention = house.attention(today, now)
        val live = house.shoppingListItems.values.filter { it.appliedBatchId == null }
        // A unidade base do produto, em que se mostra um lote congelado.
        fun baseOf(product: ProductDto) = house.units.values.firstOrNull { it.isBase && it.dimension == product.dimension }
        fun alert(lot: LotDto): LotAlert? {
            val product = house.products[lot.productId] ?: return null
            return LotAlert(
                lotId = lot.id,
                productId = product.id,
                name = product.name,
                family = house.familyName(product),
                amount = lot.quantity?.let { house.amount(product, lot, it) },
                quick = house.quickAmount(product, lot)?.let { house.amount(product, lot, it) },
                opened = lot.isOpen,
                storage = lot.storage,
                dueDate = lot.dueDate,
                preservation = lot.preservation,
                recheck = house.recheck(lot, today),
                presence = product.byPresence,
                canOpen = !lot.isOpen,
                openingPreview = lot.openingPreview(),
                opens = house.opens(product, lot)?.let { house.amount(product, lot, it) },
                openUnit = house.openUnit(product, lot),
                asksAmount = !product.byPresence && house.quickAmount(product, lot) == null,
                askUnit = if (lot.isFrozen) baseOf(product) else house.units[product.displayUnitId],
                askInitial = "1".takeIf { house.cutsInUnits(product, lot) },
            )
        }
        val meals = when {
            !online -> MealsUi.Offline
            fetched is Fetched.Done && fetched.date == today -> MealsUi.Loaded(meals(house, fetched.meals))
            fetched is Fetched.Failed -> MealsUi.Failed
            else -> MealsUi.Loading
        }
        return TodayUi(
            loaded = true,
            empty = house.products.values.none { !it.archived },
            today = today,
            dueSoonDays = house.settings.dueSoonDays,
            expired = attention.expired.mapNotNull(::alert),
            checks = attention.checks.mapNotNull(::alert),
            dueSoon = attention.dueSoon.mapNotNull(::alert),
            missing = attention.missing.map { product ->
                val total = house.total(product.id)
                MissingAlert(
                    productId = product.id,
                    name = product.name,
                    family = house.familyName(product),
                    presence = product.byPresence,
                    has = if (product.byPresence || total == Quantity.ZERO) null else house.amount(product, total),
                    minimum = product.minStock?.let { house.amount(product, Quantity.parse(it)) },
                    onList = live.firstOrNull { it.productId == product.id }?.let { house.shoppingLists[it.listId]?.name },
                )
            },
            meals = meals,
            lists = house.shoppingLists.values.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })).map { Choice(it.id, it.name) },
            online = online,
            busy = busy,
        )
    }

    private fun meals(house: House, day: PlanDays): List<MealLine> = day.cells.map { cell ->
        MealLine(
            slot = day.slot(cell.slotId)?.name.orEmpty(),
            entries = house.entryLines(cell.entries, day.recipes),
            onlyToday = cell.source == "override",
            meal = MealRef(cell.date, cell.slotId),
            done = house.doneMeal(cell.done, plan.me),
        )
    }
}
