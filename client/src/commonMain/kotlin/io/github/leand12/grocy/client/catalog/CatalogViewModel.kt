package io.github.leand12.grocy.client.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.catalog.UnitInput
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.CatalogEditor
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.NamedKind
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.catalog_deleted
import io.github.leand12.grocy.client.resources.catalog_saved
import io.github.leand12.grocy.client.resources.err_barcode_taken
import io.github.leand12.grocy.client.resources.err_dimension_locked
import io.github.leand12.grocy.client.resources.err_duplicate
import io.github.leand12.grocy.client.resources.err_category_cycle
import io.github.leand12.grocy.client.resources.err_image_too_large
import io.github.leand12.grocy.client.resources.err_invalid_category
import io.github.leand12.grocy.client.resources.err_invalid_parent
import io.github.leand12.grocy.client.resources.err_invalid_rule
import io.github.leand12.grocy.client.resources.err_in_use
import io.github.leand12.grocy.client.resources.err_invalid_barcode
import io.github.leand12.grocy.client.resources.err_invalid_name
import io.github.leand12.grocy.client.resources.err_invalid_quantity
import io.github.leand12.grocy.client.resources.err_invalid_value
import io.github.leand12.grocy.client.resources.err_product_in_use
import io.github.leand12.grocy.client.resources.err_redundant_conversion
import io.github.leand12.grocy.client.resources.err_stock_mode_locked
import io.github.leand12.grocy.client.resources.err_unit_in_use
import io.github.leand12.grocy.client.resources.err_unit_not_convertible
import io.github.leand12.grocy.client.resources.err_unsupported_image
import io.github.leand12.grocy.client.resources.stock_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource

@Serializable
data object CatalogRoute

enum class CatalogSection { Products, Units, Categories, Locations, Stores, MealSlots }

/** Um produto na lista do catálogo. */
data class ProductLine(val id: String, val name: String, val category: String?, val unit: UnitDto?, val presence: Boolean, val archived: Boolean)

data class CatalogUi(
    val loaded: Boolean = false,
    val query: String = "",
    val showArchived: Boolean = false,
    val products: List<ProductLine> = emptyList(),
    /** As do sistema primeiro, pela ordem delas; depois as da casa. */
    val units: List<UnitDto> = emptyList(),
    val named: Map<NamedKind, List<NamedItemDto>> = emptyMap(),
    val online: Boolean = true,
    val busy: Boolean = false,
)

/** O que o servidor recusou, em palavras (docs/catalogo.md, Erros). */
internal fun catalogError(e: Exception): StringResource = when ((e as? ApiFailure)?.code) {
    "duplicate" -> Res.string.err_duplicate
    "invalid_name" -> Res.string.err_invalid_name
    "dimension_locked" -> Res.string.err_dimension_locked
    "stock_mode_locked" -> Res.string.err_stock_mode_locked
    "product_in_use" -> Res.string.err_product_in_use
    "barcode_taken" -> Res.string.err_barcode_taken
    "invalid_barcode" -> Res.string.err_invalid_barcode
    "invalid_quantity" -> Res.string.err_invalid_quantity
    "redundant_conversion" -> Res.string.err_redundant_conversion
    "unit_in_use" -> Res.string.err_unit_in_use
    "in_use" -> Res.string.err_in_use
    "unit_not_convertible" -> Res.string.err_unit_not_convertible
    "unsupported_image" -> Res.string.err_unsupported_image
    "image_too_large" -> Res.string.err_image_too_large
    "invalid_parent" -> Res.string.err_invalid_parent
    "invalid_category" -> Res.string.err_invalid_category
    "invalid_rule" -> Res.string.err_invalid_rule
    "category_cycle" -> Res.string.err_category_cycle
    null -> Res.string.stock_failed
    else -> Res.string.err_invalid_value
}

/**
 * O catálogo (docs/fluxos.md, Navegação): os produtos, as unidades e as listas com nome. Vê-se sem
 * rede, a partir da casa guardada; mudar precisa de rede.
 */
class CatalogViewModel(store: HouseStore, private val editor: CatalogEditor, connectivity: Connectivity) : ViewModel() {
    private val query = MutableStateFlow("")
    private val showArchived = MutableStateFlow(false)
    private val mealSlots = MutableStateFlow<List<NamedItemDto>>(emptyList())
    private val busy = MutableStateFlow(false)
    private val messages = Channel<StringResource>(Channel.BUFFERED)
    val events = messages.receiveAsFlow()

    val state: StateFlow<CatalogUi> = combine(
        store.house,
        combine(query, showArchived) { q, a -> q to a },
        mealSlots,
        connectivity.online,
        busy,
    ) { house, (query, showArchived), mealSlots, online, busy ->
        if (house == null) return@combine CatalogUi()
        val text = query.trim().lowercase()
        fun ordered(items: Collection<NamedItemDto>) = items.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
        CatalogUi(
            loaded = true,
            query = query,
            showArchived = showArchived,
            products = house.products.values
                .filter { (showArchived || !it.archived) && text in it.name.lowercase() }
                .sortedBy { it.name.lowercase() }
                .map { ProductLine(it.id, it.name, it.categoryId?.let { c -> house.categories[c]?.name }, house.units[it.displayUnitId], it.stockMode == "presence", it.archived) },
            units = house.units.values.sortedWith(compareBy({ !it.isSystem }, { it.sortOrder }, { it.name.lowercase() })),
            named = mapOf(
                NamedKind.Category to ordered(house.categories.values.map { NamedItemDto(it.id, it.name, it.sortOrder) }),
                NamedKind.Location to ordered(house.locations.values),
                NamedKind.Store to ordered(house.stores.values),
                NamedKind.MealSlot to mealSlots,
            ),
            online = online,
            busy = busy,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogUi())

    init {
        // As refeições do dia não vêm no pull.
        viewModelScope.launch { connectivity.online.collect { if (it) loadMealSlots() } }
    }

    fun setQuery(text: String) {
        query.value = text
    }

    fun toggleArchived() {
        showArchived.value = !showArchived.value
    }

    /** Sem [id], acrescenta no fim da lista. */
    fun saveNamed(kind: NamedKind, id: String?, name: String) = act(Res.string.catalog_saved, kind) {
        val list = state.value.named[kind].orEmpty()
        val order = list.firstOrNull { it.id == id }?.sortOrder ?: list.size
        editor.saveNamed(kind, id, NamedItemInput(name.trim(), order))
    }

    fun deleteNamed(kind: NamedKind, id: String) = act(Res.string.catalog_deleted, kind) { editor.deleteNamed(kind, id) }

    /** Sobe ou desce um item uma posição. */
    fun move(kind: NamedKind, id: String, up: Boolean) {
        val list = state.value.named[kind].orEmpty().toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = if (up) from - 1 else from + 1
        if (from < 0 || to !in list.indices) return
        list.add(to, list.removeAt(from))
        act(null, kind) { editor.reorder(kind, list) }
    }

    fun saveUnit(id: String?, input: UnitInput) = act(Res.string.catalog_saved) { editor.saveUnit(id, input) }

    fun deleteUnit(id: String) = act(Res.string.catalog_deleted) { editor.deleteUnit(id) }

    private fun loadMealSlots() {
        viewModelScope.launch {
            try {
                mealSlots.value = editor.mealSlots()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    private fun act(done: StringResource?, kind: NamedKind? = null, block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            val message = try {
                block()
                if (kind == NamedKind.MealSlot) mealSlots.value = editor.mealSlots()
                done
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                catalogError(e)
            } finally {
                busy.value = false
            }
            message?.let { messages.send(it) }
        }
    }
}
