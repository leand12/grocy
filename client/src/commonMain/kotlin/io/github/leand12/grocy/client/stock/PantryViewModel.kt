package io.github.leand12.grocy.client.stock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.CategoryLine
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.Packs
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.byPresence
import io.github.leand12.grocy.client.data.isOpen
import io.github.leand12.grocy.client.data.lotsInUse
import io.github.leand12.grocy.client.data.packs
import io.github.leand12.grocy.client.data.pantryCategories
import io.github.leand12.grocy.client.data.quantity
import io.github.leand12.grocy.client.ui.DueTone
import io.github.leand12.grocy.stock.LotPreservation
import kotlin.time.Clock
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.units.Quantity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Um produto na Despensa. [amount] null quer dizer "Há" (por presença) ou "Acabou" (sem stock), conforme
 * [inStock]; [nextDue] é a validade mais próxima. Um pai mostra a família toda, e [varieties] são as
 * linhas das variedades, que só se veem com [expanded]. Os lotes do próprio pai (a batata da horta) são
 * a linha da [unknownVariety], no fim das variedades, e abrem a ficha do pai.
 */
data class PantryRow(
    val productId: String,
    val name: String,
    val inStock: Boolean,
    /**
     * O total, na unidade de visualização, com o congelado: a Despensa não mostra o frio, só o aberto
     * (docs/fluxos.md, percurso 4). Com [packs], vai à esquerda delas.
     */
    val amount: Amount?,
    /** Quanto há em embalagens, uma linha por tamanho, quando se conta assim. */
    val packs: Packs? = null,
    val opened: Boolean,
    val nextDue: String?,
    val preservation: LotPreservation?,
    val tone: DueTone?,
    val varieties: List<PantryRow> = emptyList(),
    val expanded: Boolean = false,
    val unknownVariety: Boolean = false,
) {
    /** A chave na lista: a variedade desconhecida tem o produto do pai, que já é a chave dele. */
    val key: String get() = if (unknownVariety) "$productId:desconhecida" else productId
}

/** Uma secção da Despensa: a categoria raiz ([title] null é "Sem categoria", no fim). */
data class PantrySection(val title: String?, val rows: List<PantryRow>)

data class PantryUi(
    val loaded: Boolean = false,
    /** A casa ainda não tem produtos. */
    val empty: Boolean = false,
    val query: String = "",
    val locations: List<NamedItemDto> = emptyList(),
    val location: String? = null,
    /** As categorias, cada uma logo a seguir à de cima; escolher uma mostra também as de baixo. */
    val categories: List<CategoryLine> = emptyList(),
    val category: String? = null,
    val alsoEmpty: Boolean = false,
    val sections: List<PantrySection> = emptyList(),
)

/**
 * A Despensa (docs/fluxos.md, percurso 4): os produtos com stock, por secções da categoria raiz, com
 * pesquisa e filtros por localização e por categoria. Funciona sem rede.
 */
class PantryViewModel(store: HouseStore) : ViewModel() {
    private val query = MutableStateFlow("")
    private val location = MutableStateFlow<String?>(null)
    private val category = MutableStateFlow<String?>(null)
    private val alsoEmpty = MutableStateFlow(false)
    private val expanded = MutableStateFlow(emptySet<String>())

    private val filters = combine(query, location, category, alsoEmpty, expanded) { query, location, category, alsoEmpty, expanded ->
        Filters(query, location, category, alsoEmpty, expanded)
    }

    val state: StateFlow<PantryUi> = combine(store.house, filters, stockClock()) { house, filters, _ ->
        if (house == null) PantryUi() else build(house, filters)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PantryUi())

    fun setQuery(text: String) {
        query.value = text
    }

    /** null mostra todas as localizações. */
    fun setLocation(id: String?) {
        location.value = id
    }

    /** null mostra todas as categorias; uma categoria mostra também as que estão por baixo. */
    fun setCategory(id: String?) {
        category.value = id
    }

    fun toggleAlsoEmpty() {
        alsoEmpty.value = !alsoEmpty.value
    }

    /** Abre ou fecha as variedades de um pai. */
    fun toggleExpanded(productId: String) {
        expanded.value = if (productId in expanded.value) expanded.value - productId else expanded.value + productId
    }

    private class Filters(val query: String, val location: String?, val category: String?, val alsoEmpty: Boolean, val expanded: Set<String>)

    private fun build(house: House, filters: Filters): PantryUi {
        val today = today()
        val tree = house.tree
        val text = filters.query.trim().lowercase()
        val chains = house.products.keys.associateWith { tree.categoryChain(tree.categoryOf(it)) }
        val category = filters.category?.takeIf { it in house.categories }
        // A pesquisa encontra o nome do produto ou o de uma categoria dele: "legumes" mostra as batatas.
        fun matches(product: ProductDto) =
            text in product.name.lowercase() || chains.getValue(product.id).any { id -> house.categories[id]?.name?.lowercase()?.contains(text) == true }

        fun row(product: ProductDto, all: List<LotDto> = house.lotsInUse(product.id), unknownVariety: Boolean = false): PantryRow? {
            val lots = if (filters.location == null) all else all.filter { it.locationId == filters.location }
            // Sem stock só aparecem com "Também sem stock", e nunca filtrados por localização; a variedade desconhecida, nunca.
            if (lots.isEmpty() && (!filters.alsoEmpty || filters.location != null || unknownVariety)) return null
            val now = Clock.System.now()
            val next = all.filter { it.dueDate != null || it.preservation?.issue != null }.minWithOrNull(
                compareBy({ it.stockTone(today, house.settings.dueSoonDays, now)?.ordinal ?: Int.MAX_VALUE }, { it.dueDate }),
            )
            val total = all.fold(Quantity.ZERO) { sum, lot -> sum + (lot.quantity ?: Quantity.ZERO) }
            return PantryRow(
                productId = product.id,
                name = product.name,
                inStock = all.isNotEmpty(),
                // O congelado soma-se, na unidade de visualização: a cebola em unidades diz "4,667 un", e não "4 un ❄ 100 g".
                amount = if (product.byPresence || total == Quantity.ZERO) null else house.amount(product, total),
                packs = if (product.byPresence) null else house.packs(product, all),
                opened = all.any { it.isOpen },
                nextDue = next?.dueDate,
                preservation = next?.preservation,
                tone = next?.stockTone(today, house.settings.dueSoonDays, now),
                unknownVariety = unknownVariety,
            )
        }

        // As linhas são os produtos sem pai; as variedades ficam dentro do pai.
        val rows = house.products.values
            .filter { !it.archived && it.parentId == null }
            .filter { category == null || category in chains.getValue(it.id) }
            .mapNotNull { top ->
                val varieties = tree.varietiesOf(top.id).mapNotNull { house.products[it] }.filter { !it.archived }
                val found = varieties.filter { text.isNotEmpty() && matches(it) }
                if (!matches(top) && found.isEmpty()) return@mapNotNull null
                val main = row(top) ?: return@mapNotNull null
                // Uma variedade encontrada pela pesquisa abre o pai.
                val open = top.id in filters.expanded || found.isNotEmpty()
                // Os lotes do próprio pai, se ele tiver variedades, vêm no fim como "Variedade desconhecida".
                val unknown = if (varieties.isEmpty()) null else row(top, house.lotsInUse(top.id).filter { it.productId == top.id }, unknownVariety = true)
                main.copy(varieties = varieties.mapNotNull { row(it) }.sortedBy { it.name.lowercase() } + listOfNotNull(unknown), expanded = open)
            }
        val categories = house.categories
        val sections = rows.groupBy { tree.rootOf(tree.categoryOf(it.productId)) }
            .entries
            .sortedWith(compareBy({ it.key == null }, { categories[it.key]?.sortOrder ?: 0 }, { categories[it.key]?.name?.lowercase() }))
            .map { (root, sectionRows) -> PantrySection(root?.let { categories[it]?.name }, sectionRows.sortedBy { it.name.lowercase() }) }
        return PantryUi(
            loaded = true,
            empty = house.products.values.none { !it.archived },
            query = filters.query,
            locations = house.locations.values.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })),
            location = filters.location,
            categories = house.pantryCategories(filters.location, filters.alsoEmpty, category),
            category = category,
            alsoEmpty = filters.alsoEmpty,
            sections = sections,
        )
    }
}
