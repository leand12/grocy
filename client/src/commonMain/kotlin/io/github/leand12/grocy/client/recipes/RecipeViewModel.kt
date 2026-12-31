package io.github.leand12.grocy.client.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.catalog.spokenName
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.DoneMeal
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.MealRef
import io.github.leand12.grocy.client.data.MissingItem
import io.github.leand12.grocy.client.data.Plan
import io.github.leand12.grocy.client.data.Recipes
import io.github.leand12.grocy.client.data.Stock
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.byPresence
import io.github.leand12.grocy.client.data.converter
import io.github.leand12.grocy.client.data.doneMeal
import io.github.leand12.grocy.client.data.shortfall
import io.github.leand12.grocy.client.data.sourceLink
import io.github.leand12.grocy.client.data.total
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.recipe_meal_taken
import io.github.leand12.grocy.client.resources.recipe_nothing
import io.github.leand12.grocy.client.resources.stock_failed
import io.github.leand12.grocy.client.stock.Choice
import io.github.leand12.grocy.client.stock.StockActions
import io.github.leand12.grocy.client.stock.StockEvent
import io.github.leand12.grocy.client.stock.parse
import io.github.leand12.grocy.client.ui.familyName
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.recipes.RecipeAvailabilityDto
import io.github.leand12.grocy.recipes.RecipeDto
import io.github.leand12.grocy.stock.AdjustInput
import io.github.leand12.grocy.stock.MissingDto
import io.github.leand12.grocy.units.Quantity
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/** Uma receita; sem [servings], com as porções dela. Do plano, vem com as porções da refeição. */
@Serializable
data class RecipeRoute(val id: String, val servings: String? = null, val mealDate: String? = null, val slotId: String? = null)

/**
 * A refeição do plano para que se cozinha (docs/plano.md, Refeições feitas). [fromRoute]: a receita
 * abriu-se a partir dela; senão, é a de hoje por fazer com esta receita, e a app pergunta se é para ela.
 */
data class RecipeMeal(val ref: MealRef, val slot: String, val date: LocalDate, val done: DoneMeal?, val fromRoute: Boolean)

/** Como um ingrediente está no stock (docs/receitas.md, Disponibilidade). */
sealed interface IngredientStatus {
    /** Chega a quantidade. */
    data object Enough : IngredientStatus

    /** Há (só ver se há, q.b. ou por presença). */
    data object Has : IngredientStatus

    data object None : IngredientStatus

    /** Não chega: só há isto. */
    data class Only(val amount: Amount?) : IngredientStatus

    /** Não conta para o stock. */
    data object Ignored : IngredientStatus
}

/** O que diz a regra de stock por baixo do nome, quando não é descontar. */
enum class RuleNote { Check, Ignore, Presence }

/** [amount] null é q.b. */
data class IngredientLine(
    val id: String,
    val productId: String,
    val name: String,
    /** Numa variedade, o nome da família, que vai antes do dela ("Leite › Meio-gordo"). */
    val family: String? = null,
    val amount: Amount?,
    val section: String?,
    val note: String?,
    val rule: RuleNote?,
    val status: IngredientStatus?,
    /** Num ingrediente genérico (um pai), os produtos da família com stock, pela ordem de uso. */
    val varieties: List<VarietyOption> = emptyList(),
    /** A variedade escolhida; sem ela, tira-se pela ordem de uso, a começar na primeira. */
    val chosen: String? = null,
    /** Se falta, as listas onde já está (ele ou uma variedade dele), pelo nome. */
    val lists: List<String> = emptyList(),
)

/** Um produto da família com stock, para escolher de onde tirar ("Arroz basmati · 500 g"). */
data class VarietyOption(val productId: String, val name: String, val amount: Amount?)

/** Um produto que o stock dizia que não havia, ao cozinhar, com o que é preciso para o acertar. */
data class CookedMissing(val productId: String, val name: String, val missing: Amount?, val current: Quantity?, val unit: UnitDto?)

data class RecipeUi(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val online: Boolean = true,
    val name: String = "",
    val prepMinutes: Int? = null,
    val baseServings: Quantity? = null,
    val servings: Quantity? = null,
    val ingredients: List<IngredientLine> = emptyList(),
    /** Quantos ingredientes não chegam; null enquanto a disponibilidade não chega. */
    val missing: Int? = null,
    /** O produto e a quantidade que ainda falta, depois de contar o que já está nas listas. */
    val toBuy: List<Pair<String, Amount?>> = emptyList(),
    val instructions: String? = null,
    val imageId: String? = null,
    /** De onde veio a receita, pronto a abrir no browser ([sourceLink]). */
    val sourceUrl: String? = null,
    val lists: List<Choice> = emptyList(),
    /** Depois de cozinhar: o que o stock dizia que não havia (vazio se havia tudo). */
    val cooked: List<CookedMissing>? = null,
    val meal: RecipeMeal? = null,
    val busy: Boolean = false,
)

private class Inputs(val house: House?, val online: Boolean, val busy: Boolean)

/**
 * Uma receita aberta (docs/fluxos.md, percurso 5): os ingredientes escalados às porções, cada um com o
 * seu estado, cozinhar e pôr na lista o que falta. A disponibilidade vem do servidor.
 */
class RecipeViewModel(
    private val route: RecipeRoute,
    private val recipes: Recipes,
    private val store: HouseStore,
    private val plan: Plan,
    stock: Stock,
    connectivity: Connectivity,
) : ViewModel() {
    private val meal = MutableStateFlow<RecipeMeal?>(null)
    private val recipe = MutableStateFlow<RecipeDto?>(null)
    private val failed = MutableStateFlow(false)
    private val servings = MutableStateFlow(route.servings?.let(Quantity::parse))
    private val availability = MutableStateFlow<RecipeAvailabilityDto?>(null)
    private val cooked = MutableStateFlow<List<MissingDto>?>(null)
    private val cookingState = MutableStateFlow(false)
    private val listingState = MutableStateFlow(false)

    /** "Cozinhei" e "Pôr na lista" a correr, lidos sem atraso: os painéis deles fecham quando acabam (docs/fluxos.md, Esperar pela rede). */
    val cooking: StateFlow<Boolean> = cookingState.asStateFlow()
    val listing: StateFlow<Boolean> = listingState.asStateFlow()

    /** De que produto da família tira cada ingrediente genérico, pelo id do pai (docs/receitas.md, Cozinhar). */
    private val choices = MutableStateFlow(emptyMap<String, String>())

    /** O resto do estado do ecrã, que o combine não junta todo de uma vez. */
    private class After(val failed: Boolean, val cooked: List<MissingDto>?, val meal: RecipeMeal?, val choices: Map<String, String>)
    private var checking: Job? = null

    val actions = StockActions(stock, viewModelScope) { event ->
        // Desfazer o "Cozinhei" tira o aviso do que faltava; acertar só muda o que há.
        if (event is StockEvent.Undone && event.batch.recipeId != null) {
            cooked.value = null
            // Desfazer o "Cozinhei" de uma refeição desmarca-a.
            findMeal()
        }
        check()
    }

    private val inputs = combine(store.house, connectivity.online, actions.busy, cooking, listing) { house, online, busy, cooking, listing ->
        Inputs(house, online, busy || cooking || listing)
    }

    private val after = combine(failed, cooked, meal, choices) { failed, cooked, meal, choices -> After(failed, cooked, meal, choices) }

    val state: StateFlow<RecipeUi> = combine(inputs, recipe, servings, availability, after) { inputs, recipe, servings, availability, after ->
        build(inputs, recipe, servings, availability, after.failed, after.cooked, after.choices).copy(meal = after.meal)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipeUi())

    init {
        load()
        // Editada noutro ecrã: lê-se outra vez, com as porções escolhidas.
        viewModelScope.launch { recipes.edits.drop(1).collect { load() } }
    }

    fun load() {
        failed.value = false
        viewModelScope.launch {
            try {
                val loaded = recipes.get(route.id)
                if (servings.value == null) servings.value = Quantity.parse(loaded.servings)
                recipe.value = loaded
                check()
                findMeal()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed.value = true
            }
        }
    }

    /** Mais ou menos uma porção, nunca abaixo de uma. As quantidades recalculam-se logo; o estado vem a seguir. */
    fun changeServings(delta: Int) {
        val current = servings.value ?: return
        val next = current + Quantity(delta * Quantity.ONE.milli)
        if (next < Quantity.ONE) return
        servings.value = next
        cooked.value = null
        check(after = 300)
    }

    /**
     * Num ingrediente genérico ([parentId]), tira só de [productId]; outra vez o mesmo volta à ordem de uso
     * da família. A escolha fica só no ecrã (docs/receitas.md, Cozinhar).
     */
    fun choose(parentId: String, productId: String) {
        choices.value = if (choices.value[parentId] == productId) choices.value - parentId else choices.value + (parentId to productId)
    }

    /**
     * "Cozinhei": desconta logo, e o "Desfazer" vem no aviso (docs/fluxos.md, Regras comuns). Com
     * [forMeal], liga-se à refeição do plano, que fica feita; o ecrã pergunta antes quando é preciso.
     */
    fun cook(forMeal: Boolean) {
        val current = recipe.value ?: return
        val portions = servings.value ?: return
        if (cookingState.value) return
        cookingState.value = true
        val ref = if (forMeal) meal.value?.ref else null
        viewModelScope.launch {
            try {
                val result = recipes.cook(current.id, portions, ref, choices.value)
                cooked.value = result.missing
                val batch = result.batch
                actions.send(if (batch != null) StockEvent.Cooked(batch, current.name) else StockEvent.Notice(Res.string.recipe_nothing))
                check()
                if (ref != null) findMeal()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiFailure) {
                // Outra pessoa cozinhou para a refeição entretanto: o ecrã passa a dizer quem.
                if (e.code == "meal_already_done") {
                    findMeal()
                    actions.send(StockEvent.Notice(Res.string.recipe_meal_taken))
                } else {
                    actions.send(StockEvent.Failed(Res.string.stock_failed))
                }
            } catch (_: Exception) {
                actions.send(StockEvent.Failed(Res.string.stock_failed))
            } finally {
                cookingState.value = false
            }
        }
    }

    /** A refeição da rota, ou a de hoje por fazer com esta receita; sem rede ou sem plano, fica sem refeição. */
    private fun findMeal() {
        viewModelScope.launch {
            meal.value = try {
                val date = route.mealDate?.let(LocalDate::parse) ?: today()
                val days = plan.days(date, date)
                val cell = if (route.slotId != null) {
                    days.cells.firstOrNull { it.slotId == route.slotId }
                } else {
                    days.cells.firstOrNull { cell -> cell.done == null && cell.entries.any { it.recipeId == route.id } }
                }
                cell?.let {
                    val house = store.load()
                    RecipeMeal(MealRef(it.date, it.slotId), days.slot(it.slotId)?.name.orEmpty(), date, house.doneMeal(it.done, plan.me), route.slotId != null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                meal.value
            }
        }
    }

    /** Acerta um produto que o stock dizia que não havia, para [text] na unidade de visualização. */
    fun adjust(productId: String, text: String): Boolean {
        val product = store.house.value?.products?.get(productId) ?: return true
        val value = parse(text)?.takeIf { it >= Quantity.ZERO } ?: return false
        actions.run { adjust(AdjustInput(productId, qty = value.toString(), unitId = product.displayUnitId)) }
        cooked.update { missing -> missing?.filterNot { it.productId == productId } }
        return true
    }

    /** Põe na lista o que falta para estas porções, como itens manuais. */
    fun putOnList(listId: String) {
        val house = store.house.value ?: return
        val current = availability.value ?: return
        val items: List<MissingItem> = house.shortfall(current).add
        val name = house.shoppingLists[listId]?.name ?: return
        if (items.isEmpty() || listingState.value) return
        listingState.value = true
        viewModelScope.launch {
            val event = try {
                recipes.putOnList(listId, items)
                StockEvent.ListedMany(items.size, name)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                StockEvent.Failed(Res.string.stock_failed)
            } finally {
                listingState.value = false
            }
            actions.send(event)
        }
    }

    /** Pergunta ao servidor se o stock chega, para as porções de agora; [after] junta vários toques num só pedido. */
    private fun check(after: Long = 0) {
        val portions = servings.value ?: return
        checking?.cancel()
        checking = viewModelScope.launch {
            delay(after.milliseconds)
            try {
                availability.value = recipes.availability(route.id, portions)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Fica o estado anterior; o próximo toque pergunta outra vez.
            }
        }
    }

    private fun build(
        inputs: Inputs,
        recipe: RecipeDto?,
        servings: Quantity?,
        availability: RecipeAvailabilityDto?,
        failed: Boolean,
        cooked: List<MissingDto>?,
        choices: Map<String, String>,
    ): RecipeUi {
        val house = inputs.house
        if (house == null || recipe == null || servings == null) return RecipeUi(loading = !failed, failed = failed, online = inputs.online)
        val base = Quantity.parse(recipe.servings)
        // A disponibilidade só vale para as porções com que foi pedida.
        val current = availability?.takeIf { Quantity.parse(it.servings) == servings }
        val lines = current?.ingredients?.associateBy { it.ingredientId }.orEmpty()
        val shortfall = current?.let { house.shortfall(it) }
        val ingredients = recipe.ingredients.map { ingredient ->
            val product = house.products[ingredient.productId]
            val needed = ingredient.qty?.let { Quantity.parse(it).scale(servings, base) }
            val line = lines[ingredient.id]
            IngredientLine(
                id = ingredient.id,
                productId = ingredient.productId,
                name = product?.name.orEmpty(),
                family = house.familyName(product),
                amount = needed?.let { qty -> product?.let { p -> shown(house, p, qty, ingredient.unitId) } },
                section = ingredient.section,
                note = ingredient.note,
                rule = when {
                    ingredient.stockRule == "check" -> RuleNote.Check
                    ingredient.stockRule == "ignore" -> RuleNote.Ignore
                    product?.byPresence == true -> RuleNote.Presence
                    else -> null
                },
                status = line?.let { status(house, ingredient.productId, it.stockRule, it.needed, it.inStock, it.enough) },
                varieties = line?.varieties.orEmpty().mapNotNull { variety ->
                    val member = house.products[variety.productId] ?: return@mapNotNull null
                    VarietyOption(member.id, member.name, variety.inStock?.let { house.amount(member, Quantity.parse(it)) })
                },
                chosen = choices[ingredient.productId],
                lists = shortfall?.listed?.get(ingredient.productId).orEmpty().mapNotNull { house.shoppingLists[it]?.name },
            )
        }
        return RecipeUi(
            loading = false,
            online = inputs.online,
            name = recipe.name,
            prepMinutes = recipe.prepMinutes,
            baseServings = base,
            servings = servings,
            ingredients = ingredients,
            missing = current?.ingredients?.count { !it.enough },
            toBuy = shortfall?.add?.mapNotNull { item ->
                val product = house.products[item.productId] ?: return@mapNotNull null
                spokenName(product.name, house.familyName(product)) to item.qty?.let { house.amount(product, it) }
            }.orEmpty(),
            instructions = recipe.instructions,
            imageId = recipe.imageId,
            sourceUrl = sourceLink(recipe.sourceUrl),
            lists = house.shoppingLists.values.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })).map { Choice(it.id, it.name) },
            cooked = cooked?.mapNotNull { missing ->
                val product = house.products[missing.productId] ?: return@mapNotNull null
                CookedMissing(
                    productId = product.id,
                    name = spokenName(product.name, house.familyName(product)),
                    missing = house.amount(product, Quantity.parse(missing.missing)),
                    current = house.converter(product).fromBase(house.total(product.id), product.displayUnitId),
                    unit = house.units[product.displayUnitId],
                )
            },
            busy = inputs.busy,
        )
    }

    /** A quantidade na unidade em que o ingrediente foi escrito ("1 chávena"); sem ela, na de visualização. */
    private fun shown(house: House, product: ProductDto, qty: Quantity, unitId: String?): Amount? {
        val unit = unitId?.let { house.units[it] }
        val inUnit = unit?.let { house.converter(product).fromBase(qty, it.id) }
        return if (unit != null && inUnit != null) Amount(inUnit, unit) else house.amount(product, qty)
    }

    private fun status(house: House, productId: String, rule: String, needed: String?, inStock: String?, enough: Boolean): IngredientStatus {
        // Só um ingrediente que desconta uma quantidade diz quanto há.
        val counted = rule == "consume" && needed != null && inStock != null
        return when {
            rule == "ignore" -> IngredientStatus.Ignored
            enough -> if (counted) IngredientStatus.Enough else IngredientStatus.Has
            counted && Quantity.parse(inStock!!) > Quantity.ZERO -> {
                val product = house.products[productId]
                IngredientStatus.Only(product?.let { house.amount(it, Quantity.parse(inStock)) })
            }
            else -> IngredientStatus.None
        }
    }
}
