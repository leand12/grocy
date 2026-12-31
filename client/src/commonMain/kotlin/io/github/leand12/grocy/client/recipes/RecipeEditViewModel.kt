package io.github.leand12.grocy.client.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.catalog.catalogError
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.Recipes
import io.github.leand12.grocy.client.data.converter
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.catalog_saved
import io.github.leand12.grocy.client.resources.err_invalid_quantity
import io.github.leand12.grocy.client.resources.err_invalid_recipe_name
import io.github.leand12.grocy.client.resources.err_invalid_servings
import io.github.leand12.grocy.client.resources.err_recipe_in_use
import io.github.leand12.grocy.client.resources.image_failed
import io.github.leand12.grocy.client.resources.image_removed
import io.github.leand12.grocy.client.resources.image_saved
import io.github.leand12.grocy.client.stock.parse
import io.github.leand12.grocy.recipes.IngredientInput
import io.github.leand12.grocy.recipes.RecipeDto
import io.github.leand12.grocy.recipes.RecipeInput
import io.github.leand12.grocy.units.Quantity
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
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource

/** O formulário de uma receita; sem [id], de uma receita nova. */
@Serializable
data class RecipeEditRoute(val id: String? = null)

/**
 * Um ingrediente como se escreve: a quantidade em texto, na unidade [unitId]; vazia, é q.b. [key]
 * distingue os ingredientes no ecrã, mesmo com o mesmo produto em duas secções.
 */
data class IngredientForm(
    val key: Int,
    val productId: String,
    val qty: String = "",
    val unitId: String? = null,
    val section: String = "",
    val note: String = "",
    val stockRule: String = "consume",
)

data class RecipeForm(
    val name: String = "",
    val servings: String = "4",
    val minutes: String = "",
    val sourceUrl: String = "",
    /** A categoria da receita (docs/receitas.md, Categorias), ou nenhuma. */
    val categoryId: String? = null,
    val instructions: String = "",
    val ingredients: List<IngredientForm> = emptyList(),
)

/** Um ingrediente no ecrã: o nome do produto e as unidades que servem para ele. */
data class EditedIngredient(val form: IngredientForm, val name: String, val units: List<UnitDto>)

data class RecipeEditUi(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val isNew: Boolean = true,
    val form: RecipeForm = RecipeForm(),
    val ingredients: List<EditedIngredient> = emptyList(),
    val archived: Boolean = false,
    val imageId: String? = null,
    /** As categorias para escolher, pela ordem delas, e se não deu para as ler. */
    val categories: List<NamedItemDto> = emptyList(),
    val categoriesFailed: Boolean = false,
    /** Os produtos para um ingrediente novo, sem os arquivados. */
    val products: List<ProductDto> = emptyList(),
    val online: Boolean = true,
    val busy: Boolean = false,
    /** Há alterações por guardar. */
    val dirty: Boolean = false,
)

sealed interface RecipeEditEvent {
    data class Message(val message: StringResource) : RecipeEditEvent
    data class Saved(val name: String) : RecipeEditEvent
    data class Created(val id: String, val name: String) : RecipeEditEvent
    data object Deleted : RecipeEditEvent
}

/**
 * Escrever uma receita (docs/fluxos.md, percurso 5): desenhado para a web, mas é o mesmo no Android.
 * Guardar envia a receita inteira, com os ingredientes pela ordem do ecrã.
 */
class RecipeEditViewModel(
    private val route: RecipeEditRoute,
    private val recipes: Recipes,
    store: HouseStore,
    connectivity: Connectivity,
) : ViewModel() {
    private val loaded = MutableStateFlow<RecipeDto?>(null)
    private val failed = MutableStateFlow(false)
    private val form = MutableStateFlow(RecipeForm())

    /** O que está gravado: o formulário tem alterações quando é diferente. */
    private val saved = MutableStateFlow(RecipeForm())
    private val busyState = MutableStateFlow(false)

    /** Um pedido a correr, lido sem atraso: a pergunta de apagar fecha quando ele acaba (docs/fluxos.md, Esperar pela rede). */
    val busy: StateFlow<Boolean> = busyState.asStateFlow()

    /** null até se lerem. */
    private val categories = MutableStateFlow<List<NamedItemDto>?>(null)
    private val categoriesFailed = MutableStateFlow(false)
    private var nextKey = 0
    private val eventChannel = Channel<RecipeEditEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    val state: StateFlow<RecipeEditUi> = combine(
        combine(loaded, failed) { l, f -> l to f },
        combine(form, saved) { f, s -> f to s },
        store.house,
        connectivity.online,
        combine(busy, categories, categoriesFailed, ::Triple),
    ) { (loaded, failed), (form, saved), house, online, (busy, categories, categoriesFailed) ->
        val ready = route.id == null || loaded != null
        RecipeEditUi(
            loading = !ready && !failed,
            failed = failed,
            isNew = route.id == null,
            form = form,
            ingredients = house?.let { h -> form.ingredients.map { line(h, it) } }.orEmpty(),
            archived = loaded?.archived ?: false,
            imageId = loaded?.imageId,
            categories = categories.orEmpty(),
            categoriesFailed = categoriesFailed,
            products = house?.products?.values.orEmpty().filter { !it.archived }.sortedBy { it.name.lowercase() },
            online = online,
            busy = busy,
            dirty = ready && form != saved,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipeEditUi())

    private val house = store.house

    init {
        route.id?.let { id ->
            viewModelScope.launch {
                try {
                    val recipe = recipes.get(id)
                    form.value = toForm(recipe)
                    saved.value = form.value
                    loaded.value = recipe
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed.value = true
                }
            }
        }
        // As categorias não vêm no pull: leem-se com rede, e outra vez quando ela volta, se ainda não se leram.
        viewModelScope.launch {
            connectivity.online.collect { online ->
                if (!online || categories.value != null) return@collect
                categoriesFailed.value = false
                try {
                    categories.value = recipes.categories()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    categoriesFailed.value = true
                }
            }
        }
    }

    fun update(change: (RecipeForm) -> RecipeForm) = form.update(change)

    /** Cria uma categoria no fim das que há, e fica escolhida (docs/fluxos.md, Criar onde se escolhe). */
    fun createCategory(name: String, onCreated: () -> Unit) {
        if (busyState.value || name.isBlank()) return
        busyState.value = true
        viewModelScope.launch {
            try {
                val created = recipes.createCategory(name, categories.value.orEmpty())
                categories.update { it.orEmpty() + created }
                form.update { it.copy(categoryId = created.id) }
                onCreated()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                eventChannel.send(RecipeEditEvent.Message(recipeError(e)))
            } finally {
                busyState.value = false
            }
        }
    }

    fun updateIngredient(key: Int, change: (IngredientForm) -> IngredientForm) =
        form.update { f -> f.copy(ingredients = f.ingredients.map { if (it.key == key) change(it) else it }) }

    /** Um ingrediente novo, no fim, na unidade de visualização do produto. */
    fun addIngredient(productId: String) {
        val product = house.value?.products?.get(productId) ?: return
        form.update { it.copy(ingredients = it.ingredients + IngredientForm(nextKey++, productId, unitId = product.displayUnitId)) }
    }

    fun removeIngredient(key: Int) = form.update { f -> f.copy(ingredients = f.ingredients.filterNot { it.key == key }) }

    /** Sobe ou desce um ingrediente uma posição: a ordem é a do ecrã. */
    fun moveIngredient(key: Int, up: Boolean) = form.update { f ->
        val list = f.ingredients.toMutableList()
        val from = list.indexOfFirst { it.key == key }
        val to = if (up) from - 1 else from + 1
        if (from < 0 || to !in list.indices) return@update f
        list.add(to, list.removeAt(from))
        f.copy(ingredients = list)
    }

    fun save() {
        val current = form.value
        val servings = parse(current.servings)?.takeIf { it > Quantity.ZERO } ?: return message(Res.string.err_invalid_servings)
        val ingredients = current.ingredients.map { ingredient ->
            val qty = ingredient.qty.takeIf { it.isNotBlank() }?.let { parse(it)?.takeIf { q -> q > Quantity.ZERO } ?: return message(Res.string.err_invalid_quantity) }
            IngredientInput(
                productId = ingredient.productId,
                qty = qty?.toString(),
                // q.b. não tem unidade.
                unitId = if (qty == null) null else ingredient.unitId,
                section = ingredient.section.trim().ifEmpty { null },
                note = ingredient.note.trim().ifEmpty { null },
                stockRule = ingredient.stockRule,
            )
        }
        val input = RecipeInput(
            name = current.name.trim(),
            instructions = current.instructions.trim().ifEmpty { null },
            servings = servings.toString(),
            prepMinutes = current.minutes.toIntOrNull(),
            sourceUrl = current.sourceUrl.trim().ifEmpty { null },
            categoryId = current.categoryId,
            ingredients = ingredients,
        )
        val id = route.id
        act {
            val recipe = if (id == null) recipes.create(input) else recipes.update(id, input)
            loaded.value = recipe
            saved.value = current
            if (id == null) RecipeEditEvent.Created(recipe.id, recipe.name) else RecipeEditEvent.Saved(recipe.name)
        }
    }

    /** A fotografia grava-se logo, à parte do "Guardar"; sem [bytes], remove-se. */
    fun setImage(bytes: ByteArray?) {
        val id = route.id ?: return
        act {
            val imageId = recipes.setImage(id, bytes)
            loaded.update { it?.copy(imageId = imageId) }
            RecipeEditEvent.Message(if (bytes == null) Res.string.image_removed else Res.string.image_saved)
        }
    }

    fun imageFailed() = message(Res.string.image_failed)

    fun toggleArchived() {
        val id = route.id ?: return
        val archived = loaded.value?.archived ?: return
        act {
            recipes.setArchived(id, !archived)
            loaded.update { it?.copy(archived = !archived) }
            RecipeEditEvent.Message(Res.string.catalog_saved)
        }
    }

    fun delete() {
        val id = route.id ?: return
        act {
            recipes.delete(id)
            RecipeEditEvent.Deleted
        }
    }

    private fun message(message: StringResource) {
        eventChannel.trySend(RecipeEditEvent.Message(message))
    }

    private fun act(block: suspend () -> RecipeEditEvent) {
        if (busyState.value) return
        busyState.value = true
        viewModelScope.launch {
            val event = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RecipeEditEvent.Message(recipeError(e))
            } finally {
                busyState.value = false
            }
            eventChannel.send(event)
        }
    }

    /** Os erros próprios das receitas; os outros são os do catálogo. */
    private fun recipeError(e: Exception): StringResource = when ((e as? ApiFailure)?.code) {
        "invalid_name" -> Res.string.err_invalid_recipe_name
        "invalid_servings" -> Res.string.err_invalid_servings
        "recipe_in_use" -> Res.string.err_recipe_in_use
        else -> catalogError(e)
    }

    /** As quantidades vêm na unidade base, e mostram-se na unidade em que foram escritas. */
    private fun toForm(recipe: RecipeDto): RecipeForm {
        val house = house.value
        return RecipeForm(
            name = recipe.name,
            servings = Quantity.parse(recipe.servings).toString().replace('.', ','),
            minutes = recipe.prepMinutes?.toString().orEmpty(),
            sourceUrl = recipe.sourceUrl.orEmpty(),
            categoryId = recipe.categoryId,
            instructions = recipe.instructions.orEmpty(),
            ingredients = recipe.ingredients.map { ingredient ->
                val product = house?.products?.get(ingredient.productId)
                // Sem unidade, a quantidade foi escrita na base; um q.b. começa na de visualização.
                val base = product?.let { p -> house.units.values.firstOrNull { it.isBase && it.dimension == p.dimension } }
                val unitId = ingredient.unitId ?: if (ingredient.qty != null) base?.id else product?.displayUnitId
                val qty = ingredient.qty?.let { base ->
                    val written = if (product != null && unitId != null) house.converter(product).fromBase(Quantity.parse(base), unitId) else null
                    (written ?: Quantity.parse(base)).toString().replace('.', ',')
                }
                IngredientForm(nextKey++, ingredient.productId, qty.orEmpty(), unitId, ingredient.section.orEmpty(), ingredient.note.orEmpty(), ingredient.stockRule)
            },
        )
    }

    private fun line(house: House, form: IngredientForm): EditedIngredient {
        val product = house.products[form.productId]
        val converter = product?.let { house.converter(it) }
        val units = house.units.values.filter { converter?.isConvertible(it.id) == true }.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
        return EditedIngredient(form, product?.name.orEmpty(), units)
    }
}
