package io.github.leand12.grocy.client.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.catalog.UnitInput
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.CatalogEditor
import io.github.leand12.grocy.client.data.CategoryLine
import io.github.leand12.grocy.client.data.RootCount
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.NamedKind
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.categoryTree
import io.github.leand12.grocy.client.data.rootCounts
import io.github.leand12.grocy.client.data.withOpenBranches
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.catalog_deleted
import io.github.leand12.grocy.client.resources.catalog_saved
import io.github.leand12.grocy.client.resources.category_created
import io.github.leand12.grocy.client.resources.category_saved
import io.github.leand12.grocy.client.resources.err_barcode_taken
import io.github.leand12.grocy.client.resources.err_category_cycle
import io.github.leand12.grocy.client.resources.err_dimension_locked
import io.github.leand12.grocy.client.resources.err_duplicate
import io.github.leand12.grocy.client.resources.err_image_too_large
import io.github.leand12.grocy.client.resources.err_in_use
import io.github.leand12.grocy.client.resources.err_invalid_barcode
import io.github.leand12.grocy.client.resources.err_invalid_category
import io.github.leand12.grocy.client.resources.err_invalid_name
import io.github.leand12.grocy.client.resources.err_invalid_parent
import io.github.leand12.grocy.client.resources.err_invalid_quantity
import io.github.leand12.grocy.client.resources.err_invalid_rule
import io.github.leand12.grocy.client.resources.err_invalid_value
import io.github.leand12.grocy.client.resources.err_product_in_use
import io.github.leand12.grocy.client.resources.err_redundant_conversion
import io.github.leand12.grocy.client.resources.err_stock_mode_locked
import io.github.leand12.grocy.client.resources.err_unit_in_use
import io.github.leand12.grocy.client.resources.err_unit_not_convertible
import io.github.leand12.grocy.client.resources.err_unsupported_image
import io.github.leand12.grocy.client.resources.stock_failed
import io.github.leand12.grocy.units.Quantity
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

enum class CatalogSection { Products, Units, Categories, Stores, MealSlots }

/**
 * Um produto na lista do catálogo: a unidade, o mínimo e o perfil de conservação. Um pai diz quantas [varieties] tem
 * e se estão abertas ([expanded]); as variedades vêm logo a seguir a ele, com [variety].
 */
data class ProductLine(
    val id: String,
    val name: String,
    val unit: UnitDto?,
    val presence: Boolean,
    val archived: Boolean,
    val minimum: Amount? = null,
    val keepInStock: Boolean = false,
    val profileKey: String? = null,
    val varieties: Int = 0,
    val expanded: Boolean = false,
    val variety: Boolean = false,
)

/** Uma secção do catálogo: a categoria, com o caminho ("Legumes e vegetais › Tubérculos"); null é "Sem categoria". */
data class ProductSection(val title: String?, val products: List<ProductLine>)

/** O formulário de uma categoria (docs/catalogo.md, Categorias); sem [id], de uma nova. */
data class CategoryForm(
    val id: String? = null,
    val name: String = "",
    val parentId: String? = null,
    /** As sugestões para um produto novo, que só se copiam ao criá-lo. */
    val dimension: String? = null,
    val displayUnitId: String? = null,
    val stockMode: String? = null,
    val profileKey: String? = null,
)

data class CatalogUi(
    val loaded: Boolean = false,
    val query: String = "",
    val showArchived: Boolean = false,
    val products: List<ProductSection> = emptyList(),
    /** As do sistema primeiro, pela ordem delas; depois as da casa. */
    val units: List<UnitDto> = emptyList(),
    val named: Map<NamedKind, List<NamedItemDto>> = emptyMap(),
    /** As refeições do dia vêm da API, e não do pull: [mealSlotsLoaded] quando já se leram, [mealSlotsFailed] quando não deu. */
    val mealSlotsLoaded: Boolean = false,
    val mealSlotsFailed: Boolean = false,
    /** As categorias em árvore que se veem, cada uma logo a seguir à de cima: as dos ramos fechados ficam de fora. */
    val categoryTree: List<CategoryLine> = emptyList(),
    /** As categorias com subcategorias, e as que estão abertas. */
    val categoryBranches: Set<String> = emptySet(),
    val openCategories: Set<String> = emptySet(),
    /** O que cada raiz tem: as subcategorias e os produtos. */
    val rootCounts: Map<String, RootCount> = emptyMap(),
    val online: Boolean = true,
    val busy: Boolean = false,
)

/** O que a lista do catálogo tem aberto ou filtrado. */
private data class Opened(val query: String, val showArchived: Boolean, val expanded: Set<String>, val openCategories: Set<String>)

/** Um aviso do catálogo; [name] entra no texto, se ele o pedir. */
data class CatalogMessage(val text: StringResource, val name: String? = null)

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
class CatalogViewModel(private val store: HouseStore, private val editor: CatalogEditor, connectivity: Connectivity) : ViewModel() {
    private val query = MutableStateFlow("")
    private val showArchived = MutableStateFlow(false)
    private val expanded = MutableStateFlow(emptySet<String>())
    private val openCategories = MutableStateFlow(emptySet<String>())
    /** null até se lerem. */
    private val mealSlots = MutableStateFlow<List<NamedItemDto>?>(null)
    private val mealSlotsFailed = MutableStateFlow(false)
    private val busy = MutableStateFlow(false)
    private val messages = Channel<CatalogMessage>(Channel.BUFFERED)
    val events = messages.receiveAsFlow()

    val state: StateFlow<CatalogUi> = combine(
        store.house,
        combine(query, showArchived, expanded, openCategories, ::Opened),
        combine(mealSlots, mealSlotsFailed, ::Pair),
        connectivity.online,
        busy,
    ) { house, (query, showArchived, expanded, openCategories), (mealSlots, mealSlotsFailed), online, busy ->
        if (house == null) return@combine CatalogUi()
        val tree = house.categoryTree()
        val text = query.trim().lowercase()
        fun ordered(items: Collection<NamedItemDto>) = items.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
        CatalogUi(
            loaded = true,
            query = query,
            showArchived = showArchived,
            products = productSections(house, text, showArchived, expanded),
            units = house.units.values.sortedWith(compareBy({ !it.isSystem }, { it.sortOrder }, { it.name.lowercase() })),
            named = mapOf(
                NamedKind.Category to ordered(house.categories.values.map { NamedItemDto(it.id, it.name, it.sortOrder) }),
                NamedKind.Store to ordered(house.stores.values),
                NamedKind.MealSlot to mealSlots.orEmpty(),
            ),
            mealSlotsLoaded = mealSlots != null,
            mealSlotsFailed = mealSlotsFailed,
            categoryTree = tree.withOpenBranches(openCategories),
            categoryBranches = tree.mapNotNullTo(mutableSetOf()) { it.parentId },
            openCategories = openCategories,
            rootCounts = house.rootCounts(),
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

    /** Abre ou fecha as variedades de um pai. */
    fun toggleExpanded(productId: String) {
        expanded.value = if (productId in expanded.value) expanded.value - productId else expanded.value + productId
    }

    /** Abre ou fecha as subcategorias de uma categoria. */
    fun toggleCategory(id: String) {
        openCategories.value = if (id in openCategories.value) openCategories.value - id else openCategories.value + id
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

    /** O formulário de uma categoria, com as sugestões que ela já tem; sem [id], de uma nova. */
    fun categoryForm(id: String?): CategoryForm {
        val house = store.house.value ?: return CategoryForm()
        val category = id?.let { house.categories[it] } ?: return CategoryForm()
        return CategoryForm(
            id = category.id,
            name = category.name,
            parentId = category.parentId,
            profileKey = category.profileKey,
            dimension = category.dimension,
            displayUnitId = category.displayUnitId,
            stockMode = category.stockMode,
        )
    }

    /** O que o formulário de uma categoria tira da casa. */
    fun categoryOptions(): CategoryOptions? = store.house.value?.let(::CategoryOptions)

    /** Grava a categoria inteira; uma nova vai para o fim das irmãs. Os ramos por cima dela abrem-se, para se ver onde ficou. */
    fun saveCategory(form: CategoryForm) {
        val house = store.house.value ?: return
        val input = CategoryOptions(house).input(form)
        act(if (form.id == null) Res.string.category_created else Res.string.category_saved, name = input.name) {
            editor.saveCategory(form.id, input)
            openCategories.value += house.tree.categoryChain(form.parentId)
        }
    }

    /** Sobe ou desce uma categoria uma posição, entre as irmãs. */
    fun moveCategory(id: String, up: Boolean) {
        val house = store.house.value ?: return
        val tree = house.categoryTree()
        val parentId = tree.firstOrNull { it.id == id }?.parentId
        val siblings = tree.filter { it.parentId == parentId }.map { NamedItemDto(it.id, it.name, house.categories[it.id]?.sortOrder ?: 0) }.toMutableList()
        val from = siblings.indexOfFirst { it.id == id }
        val to = if (up) from - 1 else from + 1
        if (from < 0 || to !in siblings.indices) return
        siblings.add(to, siblings.removeAt(from))
        act(null, NamedKind.Category) { editor.reorder(NamedKind.Category, siblings) }
    }

    fun saveUnit(id: String?, input: UnitInput) = act(Res.string.catalog_saved) { editor.saveUnit(id, input) }

    fun deleteUnit(id: String) = act(Res.string.catalog_deleted) { editor.deleteUnit(id) }

    /** Lê as refeições do dia. Se falhar depois de já se terem lido, fica a lista que havia. */
    fun loadMealSlots() {
        mealSlotsFailed.value = false
        viewModelScope.launch {
            try {
                mealSlots.value = editor.mealSlots()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mealSlotsFailed.value = mealSlots.value == null
            }
        }
    }

    /** [name] entra no aviso: "Categoria «Fruta» guardada.". */
    private fun act(done: StringResource?, kind: NamedKind? = null, name: String? = null, block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            val message = try {
                block()
                if (kind == NamedKind.MealSlot) mealSlots.value = editor.mealSlots()
                done?.let { CatalogMessage(it, name) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                CatalogMessage(catalogError(e))
            } finally {
                busy.value = false
            }
            message?.let { messages.send(it) }
        }
    }
}

/**
 * Os produtos por categorias e, dentro delas, por famílias (docs/clientes.md, Catálogo): uma secção por
 * categoria, pela ordem da árvore, e "Sem categoria" no fim; cada pai com as variedades logo a seguir,
 * quando abertas. A pesquisa encontra o pai ou uma variedade; uma variedade encontrada abre o pai.
 */
private fun productSections(house: House, text: String, showArchived: Boolean, expanded: Set<String>): List<ProductSection> {
    fun line(product: ProductDto, varieties: Int = 0, open: Boolean = false, variety: Boolean = false) = ProductLine(
        id = product.id,
        name = product.name,
        unit = house.units[product.displayUnitId],
        presence = product.stockMode == "presence",
        archived = product.archived,
        minimum = product.minStock?.let { house.amount(product, Quantity.parse(it)) },
        keepInStock = product.keepInStock,
        profileKey = house.tree.profileKey(product.id),
        varieties = varieties,
        expanded = open,
        variety = variety,
    )
    val shown = { product: ProductDto -> showArchived || !product.archived }
    val families = house.products.values
        .filter { it.parentId == null && shown(it) }
        .sortedBy { it.name.lowercase() }
        .mapNotNull { top ->
            val varieties = house.tree.varietiesOf(top.id).mapNotNull { house.products[it] }.filter(shown).sortedBy { it.name.lowercase() }
            val found = varieties.filter { text.isNotEmpty() && text in it.name.lowercase() }
            if (text !in top.name.lowercase() && found.isEmpty()) return@mapNotNull null
            val open = varieties.isNotEmpty() && (top.id in expanded || found.isNotEmpty())
            top.categoryId?.takeIf { it in house.categories } to listOf(line(top, varieties.size, open)) + if (open) varieties.map { line(it, variety = true) } else emptyList()
        }
        .groupBy({ it.first }, { it.second })
    // A ordem da árvore, a mesma do separador das categorias.
    val order = house.categoryTree().withIndex().associate { (i, line) -> line.id to (i to line.path) }
    return families.entries
        .sortedBy { (category, _) -> order[category]?.first ?: Int.MAX_VALUE }
        .map { (category, lines) -> ProductSection(order[category]?.second, lines.flatten()) }
}
