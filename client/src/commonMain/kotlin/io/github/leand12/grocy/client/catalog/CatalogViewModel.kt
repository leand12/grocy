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
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.NamedKind
import io.github.leand12.grocy.client.data.RootCount
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.categoryTree
import io.github.leand12.grocy.client.data.inOrder
import io.github.leand12.grocy.client.data.movedBy
import io.github.leand12.grocy.client.data.reorderedBy
import io.github.leand12.grocy.client.data.rootCounts
import io.github.leand12.grocy.client.data.withCategoryOrder
import io.github.leand12.grocy.client.data.withOpenBranches
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.catalog_deleted
import io.github.leand12.grocy.client.resources.catalog_order_saved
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
import io.github.leand12.grocy.client.resources.err_variety_name_taken
import io.github.leand12.grocy.client.resources.stock_failed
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

@Serializable
data object CatalogRoute

enum class CatalogSection { Products, Units, Categories, Stores, MealSlots, RecipeCategories }

/** As listas com nome que se leem da API, e não vêm no pull. */
private val FROM_API = NamedKind.entries.filter { it.fromApi }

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
    /**
     * As refeições do dia e as categorias das receitas vêm da API, e não do pull ([NamedKind.fromApi]): [fetched] tem
     * as que já se leram, e [fetchFailed] as que não deu para ler.
     */
    val fetched: Set<NamedKind> = emptySet(),
    val fetchFailed: Set<NamedKind> = emptySet(),
    /** As categorias em árvore que se veem, cada uma logo a seguir à de cima: as dos ramos fechados ficam de fora. */
    val categoryTree: List<CategoryLine> = emptyList(),
    /** As categorias com subcategorias, e as que estão abertas. */
    val categoryBranches: Set<String> = emptySet(),
    val openCategories: Set<String> = emptySet(),
    /** O que cada raiz tem: as subcategorias e os produtos. */
    val rootCounts: Map<String, RootCount> = emptyMap(),
    /** Se o modo Reordenar mudou a ordem e ainda não a guardou: as listas e a árvore já se mostram com ela. */
    val orderDirty: Boolean = false,
    val online: Boolean = true,
    val busy: Boolean = false,
)

/** O que a lista do catálogo tem aberto ou filtrado. */
private data class Opened(val query: String, val showArchived: Boolean, val expanded: Set<String>, val openCategories: Set<String>)

/**
 * A ordem por guardar do modo Reordenar (docs/clientes.md, Catálogo): os ids pela ordem nova, a de uma lista com nome
 * e, nas categorias, a de cada grupo de irmãs, pela de cima (null nas raízes).
 */
private data class OrderDraft(val named: Map<NamedKind, List<String>> = emptyMap(), val categories: Map<String?, List<String>> = emptyMap())

/** Um aviso do catálogo; [name] entra no texto, se ele o pedir. */
data class CatalogMessage(val text: StringResource, val name: String? = null)

/** O que o servidor recusou, em palavras (docs/catalogo.md, Erros). */
internal fun catalogError(e: Exception): StringResource = when ((e as? ApiFailure)?.code) {
    "duplicate" -> Res.string.err_duplicate
    "invalid_name" -> Res.string.err_invalid_name
    "dimension_locked" -> Res.string.err_dimension_locked
    "stock_mode_locked" -> Res.string.err_stock_mode_locked
    "product_in_use" -> Res.string.err_product_in_use
    "variety_name_taken" -> Res.string.err_variety_name_taken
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
    /** As listas que não vêm no pull, depois de lidas. */
    private val fetched = MutableStateFlow(emptyMap<NamedKind, List<NamedItemDto>>())
    private val fetchFailed = MutableStateFlow(emptySet<NamedKind>())
    private val busyState = MutableStateFlow(false)

    /** Um pedido a correr, lido sem atraso: os painéis que o mandaram fecham quando acaba (docs/fluxos.md, Esperar pela rede). */
    val busy: StateFlow<Boolean> = busyState.asStateFlow()
    private val order = MutableStateFlow(OrderDraft())
    private val messages = Channel<CatalogMessage>(Channel.BUFFERED)
    val events = messages.receiveAsFlow()

    val state: StateFlow<CatalogUi> = combine(
        store.house,
        combine(query, showArchived, expanded, openCategories, ::Opened),
        combine(fetched, fetchFailed, ::Pair),
        connectivity.online,
        combine(busy, order, ::Pair),
    ) { house, (query, showArchived, expanded, openCategories), (fetched, fetchFailed), online, (busy, order) ->
        if (house == null) return@combine CatalogUi()
        val saved = house.categoryTree()
        val tree = house.withCategoryOrder(order.categories).categoryTree()
        val text = query.trim().lowercase()
        fun ordered(items: Collection<NamedItemDto>) = items.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
        val stores = ordered(house.stores.values)
        CatalogUi(
            loaded = true,
            query = query,
            showArchived = showArchived,
            products = productSections(house, text, showArchived, expanded),
            units = house.units.values.sortedWith(compareBy({ !it.isSystem }, { it.sortOrder }, { it.name.lowercase() })),
            named = mapOf(
                NamedKind.Category to ordered(house.categories.values.map { NamedItemDto(it.id, it.name, it.sortOrder) }),
                NamedKind.Store to stores.inOrder(order.named[NamedKind.Store]) { it.id },
            ) + FROM_API.associateWith { kind -> fetched[kind].orEmpty().inOrder(order.named[kind]) { it.id } },
            fetched = fetched.keys,
            fetchFailed = fetchFailed,
            categoryTree = tree.withOpenBranches(openCategories),
            categoryBranches = tree.mapNotNullTo(mutableSetOf()) { it.parentId },
            openCategories = openCategories,
            rootCounts = house.rootCounts(),
            orderDirty = stores.reorderedBy(order.named[NamedKind.Store]) { it.id } ||
                FROM_API.any { kind -> fetched[kind].orEmpty().reorderedBy(order.named[kind]) { it.id } } ||
                order.categories.any { (parent, ids) -> saved.filter { it.parentId == parent }.reorderedBy(ids) { it.id } },
            online = online,
            busy = busy,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogUi())

    init {
        // As refeições do dia e as categorias das receitas não vêm no pull.
        viewModelScope.launch { connectivity.online.collect { online -> if (online) FROM_API.forEach(::load) } }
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

    /** Sobe ou desce um item uma posição, só no ecrã: a ordem grava-se no "Guardar" ([saveOrder]). */
    fun move(kind: NamedKind, id: String, up: Boolean) {
        val ids = state.value.named[kind].orEmpty().map { it.id }.movedBy(id, up) ?: return
        order.value = order.value.copy(named = order.value.named + (kind to ids))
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

    /** Sobe ou desce uma categoria uma posição entre as irmãs, só no ecrã, como [move]. */
    fun moveCategory(id: String, up: Boolean) {
        // As irmãs de uma linha à vista estão todas à vista, e já pela ordem por guardar.
        val tree = state.value.categoryTree
        val parentId = tree.firstOrNull { it.id == id }?.parentId
        val ids = tree.filter { it.parentId == parentId }.map { it.id }.movedBy(id, up) ?: return
        order.value = order.value.copy(categories = order.value.categories + (parentId to ids))
    }

    /**
     * Grava a ordem do modo Reordenar de uma vez: só as posições que mudaram (`CatalogEditor.reorder`). Correndo bem,
     * deixa de haver ordem por guardar, e [onSaved] sai do modo; correndo mal, a ordem fica no ecrã para tentar outra vez.
     */
    fun saveOrder(onSaved: () -> Unit) {
        val house = store.house.value ?: return
        val draft = order.value
        val saved = house.categoryTree()
        // As listas com nome já estão pela ordem nova, com a posição que cada item tem gravada.
        val named = draft.named.keys.associateWith { state.value.named[it].orEmpty() }
        act(Res.string.catalog_order_saved, onDone = { order.value = OrderDraft(); onSaved() }) {
            for ((kind, items) in named) {
                editor.reorder(kind, items)
                if (kind.fromApi) refresh(kind)
            }
            // Numa categoria, o ramo pode ter fechado depois de se mexer nele: as irmãs tiram-se da árvore inteira.
            for ((parentId, ids) in draft.categories) {
                val siblings = saved.filter { it.parentId == parentId }.map { NamedItemDto(it.id, it.name, house.categories[it.id]?.sortOrder ?: 0) }
                editor.reorder(NamedKind.Category, siblings.inOrder(ids) { it.id })
            }
        }
    }

    /** Esquece a ordem por guardar: o modo Reordenar sai sem gravar. */
    fun discardOrder() {
        order.value = OrderDraft()
    }

    fun saveUnit(id: String?, input: UnitInput) = act(Res.string.catalog_saved) { editor.saveUnit(id, input) }

    fun deleteUnit(id: String) = act(Res.string.catalog_deleted) { editor.deleteUnit(id) }

    /** Lê uma lista que não vem no pull ([NamedKind.fromApi]). Se falhar depois de já se ter lido, fica a lista que havia. */
    fun load(kind: NamedKind) {
        fetchFailed.update { it - kind }
        viewModelScope.launch {
            try {
                refresh(kind)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (kind !in fetched.value) fetchFailed.update { it + kind }
            }
        }
    }

    private suspend fun refresh(kind: NamedKind) {
        val items = editor.fetchNamed(kind)
        fetched.update { it + (kind to items) }
    }

    /** [name] entra no aviso: "Categoria «Fruta» guardada."; [onDone] corre só se tudo correr bem. */
    private fun act(done: StringResource?, kind: NamedKind? = null, name: String? = null, onDone: () -> Unit = {}, block: suspend () -> Unit) {
        if (busyState.value) return
        busyState.value = true
        viewModelScope.launch {
            val message = try {
                block()
                if (kind?.fromApi == true) refresh(kind)
                onDone()
                done?.let { CatalogMessage(it, name) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                CatalogMessage(catalogError(e))
            } finally {
                busyState.value = false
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
