package io.github.leand12.grocy.client.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.spokenName
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.Catalog
import io.github.leand12.grocy.client.data.CodeLookup
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.LastPrice
import io.github.leand12.grocy.client.data.PriceFields
import io.github.leand12.grocy.client.data.PutAway
import io.github.leand12.grocy.client.data.PutAwayResult
import io.github.leand12.grocy.client.data.ShoppingLists
import io.github.leand12.grocy.client.data.Sync
import io.github.leand12.grocy.client.data.SyncRunner
import io.github.leand12.grocy.client.data.SyncStatus
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.lastPrice
import io.github.leand12.grocy.client.data.parsePrice
import io.github.leand12.grocy.client.data.pricePer
import io.github.leand12.grocy.client.data.priceQty
import io.github.leand12.grocy.client.data.preferredBarcode
import io.github.leand12.grocy.client.data.toBase
import io.github.leand12.grocy.client.ui.PullRefresh
import io.github.leand12.grocy.client.ui.familyName
import io.github.leand12.grocy.shopping.RefreshResultDto
import io.github.leand12.grocy.shopping.ShoppingListItemDto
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
import kotlinx.datetime.LocalDate

data class ListTab(val id: String, val name: String, val open: Int)

/**
 * Um item como a lista o mostra. Sem [amount] num produto, conta como uma embalagem: [pack] é o conteúdo
 * dela e [packBrand] a marca, para se saber qual comprar ("1 embalagem · Mimosa 1 L").
 */
data class ItemRow(
    val id: String,
    val listId: String,
    val name: String,
    /** Numa variedade, o nome da família, que vai antes do dela ("Iogurte › Natural"). */
    val family: String? = null,
    val productId: String?,
    val amount: Amount?,
    val note: String?,
    val auto: Boolean,
    val inCart: Boolean,
    val brand: String?,
    val price: String?,
    /** Quem riscou: null se não está riscado, "" se fui eu. */
    val cartedBy: String?,
    /** Como mudou no último "Atualizar com o que falta". */
    val highlight: Highlight? = null,
    /** Porque um item automático tem esta quantidade, se se souber. */
    val why: AutoWhy? = null,
    val pack: Amount? = null,
    val packBrand: String? = null,
)

/** Como um item mudou no último "Atualizar com o que falta". */
enum class Highlight { New, Updated }

/**
 * Porque um item automático tem esta quantidade (docs/fluxos.md, percurso 6): quanto falta, quanto a lista
 * já cobre e quanto comprar. Por presença, os três são null. Só se sabe depois de atualizar neste dispositivo.
 */
data class AutoWhy(val missing: Amount?, val covered: Amount?, val toBuy: Amount?)

/** O resumo do último "Atualizar com o que falta". */
data class Refreshed(val until: String, val created: Int, val updated: Int, val deleted: Int)

/** Os itens de uma categoria; [category] null é "Sem categoria", que fica no fim. */
data class ItemGroup(val category: String?, val items: List<ItemRow>)

data class Suggestion(val productId: String, val name: String, val family: String?, val onList: String?)

/** Um item em texto livre riscado, numa lista qualquer: ao arrumar, sai da lista sem entrar no stock. */
data class TickedText(val id: String, val text: String)

data class ListUi(
    val loaded: Boolean = false,
    val tabs: List<ListTab> = emptyList(),
    val selected: ListTab? = null,
    val groups: List<ItemGroup> = emptyList(),
    val cart: List<ItemRow> = emptyList(),
    val query: String = "",
    val suggestions: List<Suggestion> = emptyList(),
    val online: Boolean = true,
    val web: Boolean = false,
    val pending: Int = 0,
    val sync: SyncStatus = SyncStatus(),
    /** Os riscados de todas as listas: é o que "Arrumar" aplica (docs/fluxos.md, percurso 2). */
    val tickedEverywhere: Int = 0,
    /** Os riscados em texto livre, que "Arrumar" mostra num aviso antes de os tirar da lista. */
    val tickedText: List<TickedText> = emptyList(),
    /** "Arrumar" está a correr. */
    val putting: Boolean = false,
    /** "Atualizar com o que falta" está a correr. */
    val refreshing: Boolean = false,
    /** O resumo do último, até se fechar. */
    val refreshed: Refreshed? = null,
    /** Os produtos que se podem associar a um item em texto livre. */
    val products: List<ProductDto> = emptyList(),
)

/** O que o ecrã tem de mostrar ou fazer uma vez: um aviso, ou abrir "O que entrou". */
sealed interface ListEvent {
    /** Uma escrita falhou; só acontece na web, que escreve direto pela API. */
    data object SaveFailed : ListEvent
    data object PutAwayFailed : ListEvent
    data object ListChanged : ListEvent
    data object Arrived : ListEvent
    data class AlreadyInCart(val name: String) : ListEvent
    data object RefreshFailed : ListEvent
}

/** O que ler um código abre na lista (docs/fluxos.md, percurso 1). */
sealed interface ScanResult {
    /**
     * Um produto que a casa conhece: o painel do preço. [itemId] é o item a riscar (sem ele, acrescenta-se um);
     * [fromList] é a lista de onde ele vem, se estava noutra.
     */
    data class Known(
        val productId: String,
        val name: String,
        val family: String?,
        val barcodeId: String,
        val brand: String?,
        val pack: Amount?,
        val packQty: String?,
        /** A dimensão do produto, para o preço por kg, litro ou unidade. */
        val dimension: String,
        val itemId: String?,
        val fromList: String?,
        val lastPrice: LastPrice?,
        /** O nome do pai, se o item for dele ("Batata"): riscá-lo passa-o para a variedade lida. */
        val fromParent: String? = null,
    ) : ScanResult

    /** Desconhecido e sem rede: fica como texto livre, já riscado. */
    data class Unknown(val code: String) : ScanResult

    /** Desconhecido, com rede: "Que produto é?", e depois o painel do preço (docs/fluxos.md, percurso 3). */
    data class Identify(val code: String) : ScanResult
}

private class Inputs(val house: House?, val pending: Int, val sync: SyncStatus, val online: Boolean)

/** O último "Atualizar com o que falta": a resposta (para dizer porquê de cada item automático) e o que mudou. */
private data class RefreshState(
    val result: RefreshResultDto? = null,
    val highlights: Map<String, Highlight> = emptyMap(),
    val showCard: Boolean = false,
)

/** O ecrã da Lista (docs/fluxos.md, percurso 1). */
class ListViewModel(
    private val store: HouseStore,
    private val account: Account,
    private val lists: ShoppingLists,
    sync: Sync,
    private val connectivity: Connectivity,
    private val runner: SyncRunner,
    private val putAway: PutAway,
    private val catalog: Catalog,
) : ViewModel() {
    private val selected = MutableStateFlow<String?>(null)
    private val query = MutableStateFlow("")
    private val puttingState = MutableStateFlow(false)
    private val refreshingState = MutableStateFlow(false)

    /** "Arrumar" e "Atualizar com o que falta" a correr, lidos sem atraso: os painéis deles fecham quando acabam (docs/fluxos.md, Esperar pela rede). */
    val putting: StateFlow<Boolean> = puttingState.asStateFlow()
    val refreshing: StateFlow<Boolean> = refreshingState.asStateFlow()
    private val scanState = MutableStateFlow<ScanResult?>(null)
    private val refreshState = MutableStateFlow(RefreshState())
    val pullRefresh = PullRefresh(sync, viewModelScope)

    /** O painel aberto por ler um código, ou null. */
    val scan: StateFlow<ScanResult?> = scanState
    private val eventChannel = Channel<ListEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    private val inputs = combine(store.house, store.pendingCount, sync.status, connectivity.online) { house, pending, status, online ->
        Inputs(house, pending, status, online)
    }

    val state: StateFlow<ListUi> = combine(inputs, selected, query, combine(puttingState, refreshingState, ::Pair), refreshState) { inputs, selected, query, (putting, refreshing), refresh ->
        build(inputs, selected, query, refresh).copy(putting = putting, refreshing = refreshing)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListUi())

    fun select(listId: String) {
        selected.value = listId
        query.value = ""
    }

    fun setQuery(text: String) {
        query.value = text
    }

    fun addProduct(productId: String) = write {
        lists.addItem(selectedId(), productId = productId)
        query.value = ""
    }

    /** "Acrescentar «…» como texto": texto livre, mesmo que haja um produto com esse nome. */
    fun addText() = write {
        val text = query.value.trim()
        if (text.isEmpty()) return@write
        lists.addItem(selectedId(), freeText = text)
        query.value = ""
    }

    /**
     * O Enter no campo: o produto com exatamente esse nome, se houver; senão, texto livre. Uma variedade conta com o
     * nome da família, "Licor café", porque o "Café" pode ser outro.
     */
    fun addTyped() = write {
        val text = query.value.trim()
        if (text.isEmpty()) return@write
        val house = store.house.value
        val product = house?.products?.values?.firstOrNull { !it.archived && spokenName(it.name, house.familyName(it)).equals(text, ignoreCase = true) }
        if (product != null) lists.addItem(selectedId(), productId = product.id) else lists.addItem(selectedId(), freeText = text)
        query.value = ""
    }

    fun toggle(item: ItemRow) = write { lists.setInCart(item.id, !item.inCart) }

    /**
     * Guarda a quantidade (na unidade de visualização) e a nota. Devolve false se a quantidade não for
     * um número maior do que zero; vazio quer dizer "uma embalagem".
     */
    fun save(item: ItemRow, quantity: String, note: String): Boolean {
        val text = quantity.trim().replace(',', '.')
        val value = if (text.isEmpty()) null else runCatching { Quantity.parse(text) }.getOrNull()?.takeIf { it > Quantity.ZERO } ?: return false
        write {
            val house = store.load()
            val product = item.productId?.let { house.products[it] }
            if (product != null && value != item.amount?.value) {
                val base = value?.let { house.toBase(product, it) }
                lists.setQty(item.id, base?.toString(), if (base == null) null else product.displayUnitId)
            }
            if (note.trim().ifEmpty { null } != item.note) lists.setNote(item.id, note)
        }
        return true
    }

    fun move(item: ItemRow, listId: String) = write { lists.move(item.id, listId) }

    fun delete(item: ItemRow) = write { lists.delete(item.id) }

    /** Associa um item em texto livre a um produto, também sem rede. */
    fun associate(item: ItemRow, productId: String) = write { lists.setProduct(item.id, productId) }

    fun createList(name: String) = write { lists.createList(name) }

    /**
     * Um código lido na loja: risca o item desse produto, traz-o de outra lista, ou acrescenta-o já riscado.
     * Procura primeiro no telemóvel, que é instantâneo; só um código desconhecido vai ao servidor.
     */
    fun scanned(code: String) {
        val house = store.house.value ?: return
        val barcode = house.barcodes.values.firstOrNull { it.code == code }
        if (barcode != null) return identified(CodeLookup.Known(barcode.productId, barcode.id))
        if (!connectivity.online.value) {
            scanState.value = ScanResult.Unknown(code)
            return
        }
        viewModelScope.launch {
            val lookup = try {
                catalog.lookup(code, online = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                CodeLookup.Unknown(code)
            }
            when (lookup) {
                is CodeLookup.Known -> identified(lookup)
                is CodeLookup.Unknown -> scanState.value = ScanResult.Identify(lookup.code)
            }
        }
    }

    /** O produto de um código lido: o painel do preço. */
    fun identified(known: CodeLookup.Known) {
        val house = store.house.value ?: return
        val list = state.value.selected ?: return
        val barcode = house.barcodes[known.barcodeId]
        val product = house.products[known.productId]
        if (barcode == null || product == null) {
            scanState.value = null
            return
        }
        // O item pode ser do produto lido ou, numa variedade, do pai: ler a roxa risca o item "Batata".
        val live = house.shoppingListItems.values.filter { it.appliedBatchId == null }
        fun open(productId: String?, here: Boolean) = productId?.let { id ->
            live.firstOrNull { it.productId == id && !it.inCart && (it.listId == list.id) == here }
        }
        val open = open(product.id, here = true) ?: open(product.parentId, here = true)
        if (open == null && live.any { it.listId == list.id && it.productId == product.id && it.inCart }) {
            viewModelScope.launch { eventChannel.send(ListEvent.AlreadyInCart(spokenName(product.name, house.familyName(product)))) }
            return
        }
        val other = if (open == null) open(product.id, here = false) ?: open(product.parentId, here = false) else null
        val item = open ?: other
        val storeId = house.shoppingLists[list.id]?.storeId
        scanState.value = ScanResult.Known(
            productId = product.id,
            name = product.name,
            family = house.familyName(product),
            barcodeId = barcode.id,
            brand = barcode.brand,
            pack = barcode.packQty?.let { house.amount(product, Quantity.parse(it)) },
            packQty = barcode.packQty,
            dimension = product.dimension,
            itemId = item?.id,
            fromList = other?.let { house.shoppingLists[it.listId]?.name },
            lastPrice = house.lastPrice(product.id, storeId, barcode.id, barcode.packQty),
            fromParent = item?.productId?.takeIf { it != product.id }?.let { house.products[it]?.name },
        )
    }

    /**
     * Risca o produto lido, com o preço da embalagem ou, [perUnit], por kg, litro ou unidade; vazio, risca sem preço.
     * Devolve false se o preço não for um número.
     */
    fun tickScanned(priceText: String, perUnit: Boolean = false): Boolean {
        val known = scanState.value as? ScanResult.Known ?: return true
        val price = if (priceText.isBlank()) null else parsePrice(priceText) ?: return false
        val per = priceQty(perUnit, known.packQty?.let(Quantity::parse), known.dimension)
        val fields = PriceFields(known.barcodeId, price?.toString(), if (price == null) null else per?.toString())
        val listId = selectedId()
        write {
            if (known.itemId != null) {
                lists.tickScanned(known.itemId, listId, fields, productId = known.productId.takeIf { known.fromParent != null })
            } else {
                lists.addItem(listId, productId = known.productId, inCart = true, price = fields)
            }
        }
        scanState.value = null
        return true
    }

    /** Um código que a casa não conhece fica como texto livre, já riscado (docs/fluxos.md, percurso 1). */
    fun addUnknown(text: String) {
        val unknown = scanState.value as? ScanResult.Unknown ?: return
        val listId = selectedId()
        write { lists.addItem(listId, freeText = text.trim().ifEmpty { unknown.code }, inCart = true) }
        scanState.value = null
    }

    fun dismissScan() {
        scanState.value = null
    }

    /**
     * "Arrumar": aplica os riscados de todas as listas e abre "O que entrou" (docs/fluxos.md, percurso 2).
     * [accepted] são os itens em texto livre que a pessoa viu no aviso e aceitou tirar da lista.
     */
    fun putAway(accepted: Set<String>) {
        if (puttingState.value) return
        puttingState.value = true
        viewModelScope.launch {
            val event = try {
                putAway.start()
                when (putAway.apply(accepted)) {
                    is PutAwayResult.Applied -> ListEvent.Arrived
                    PutAwayResult.ListChanged -> ListEvent.ListChanged
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ListEvent.PutAwayFailed
            } finally {
                puttingState.value = false
            }
            eventChannel.send(event)
        }
    }

    /**
     * "Atualizar com o que falta" até [until] (docs/fluxos.md, percurso 6). Os itens novos vão para esta
     * lista; os que são novos ou mudaram ficam assinalados até se fechar o resumo.
     */
    fun refreshMissing(until: LocalDate) {
        if (refreshingState.value) return
        val listId = selectedId()
        refreshingState.value = true
        viewModelScope.launch {
            val before = autoItems().associate { it.id to it.qty }
            try {
                val result = lists.refresh(listId, until)
                val highlights = autoItems().mapNotNull { item ->
                    when {
                        item.id !in before -> item.id to Highlight.New
                        before[item.id] != item.qty -> item.id to Highlight.Updated
                        else -> null
                    }
                }.toMap()
                refreshState.value = RefreshState(result = result, highlights = highlights, showCard = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                eventChannel.send(ListEvent.RefreshFailed)
            } finally {
                refreshingState.value = false
            }
        }
    }

    /** Fecha o resumo e tira os destaques; o porquê de cada item automático fica. */
    fun dismissRefresh() = refreshState.update { it.copy(showCard = false, highlights = emptyMap()) }

    private fun autoItems() = store.house.value?.shoppingListItems?.values.orEmpty().filter { it.source == "auto" && it.appliedBatchId == null }

    /** Ao abrir a Lista, ao voltar a ela e de tempos a tempos enquanto está à vista, para ver o que os outros riscaram. */
    fun sync() = runner.request()

    private fun selectedId(): String = state.value.selected?.id ?: error("Não há lista")

    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                eventChannel.send(ListEvent.SaveFailed)
            }
        }
    }

    private fun build(inputs: Inputs, selectedId: String?, query: String, refresh: RefreshState): ListUi {
        val house = inputs.house ?: return ListUi()
        val live = house.shoppingListItems.values.filter { it.appliedBatchId == null }
        val tabs = house.shoppingLists.values
            .sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
            .map { list -> ListTab(list.id, list.name, live.count { it.listId == list.id && !it.inCart }) }
        val selected = tabs.firstOrNull { it.id == selectedId } ?: tabs.firstOrNull()
        val rows = live.filter { it.listId == selected?.id }.map { row(house, it, refresh) }
        // Pela categoria raiz, que costuma ser a secção da loja (Legumes e vegetais, e não Tubérculos).
        val categories = house.categories.values.associateBy { it.id }
        val groups = rows.filterNot { it.inCart }
            .groupBy { row -> row.productId?.let { house.tree.rootOf(house.tree.categoryOf(it)) }?.let { categories[it] } }
            .entries
            .sortedWith(compareBy({ it.key == null }, { it.key?.sortOrder ?: 0 }, { it.key?.name?.lowercase() }))
            .map { (category, items) -> ItemGroup(category?.name, items.sortedBy { spokenName(it.name, it.family).lowercase() }) }
        return ListUi(
            loaded = true,
            tabs = tabs,
            selected = selected,
            groups = groups,
            cart = rows.filter { it.inCart }.sortedBy { spokenName(it.name, it.family).lowercase() },
            query = query,
            suggestions = suggestions(house, live, query),
            online = inputs.online,
            web = account.isWeb,
            pending = inputs.pending,
            sync = inputs.sync,
            tickedEverywhere = live.count { it.inCart },
            tickedText = live.filter { it.inCart && it.productId == null }
                .map { TickedText(it.id, it.freeText.orEmpty()) }
                .sortedBy { it.text.lowercase() },
            refreshed = refresh.result?.takeIf { refresh.showCard }?.let { Refreshed(it.until, it.created, it.updated, it.deleted) },
            products = house.products.values.filter { !it.archived }.sortedBy { it.name.lowercase() },
        )
    }

    private fun row(house: House, item: ShoppingListItemDto, refresh: RefreshState): ItemRow {
        val product = item.productId?.let { house.products[it] }
        val me = account.userId
        val line = refresh.result?.lines?.firstOrNull { it.itemId == item.id }?.takeIf { item.source == "auto" }
        fun shown(qty: String?) = product?.let { p -> qty?.let { house.amount(p, Quantity.parse(it)) } }
        // Sem quantidade, a embalagem que conta: a do código lido ou a preferida (docs/lista-de-compras.md).
        val pack = product?.takeIf { item.qty == null }?.let { p -> item.barcodeId?.let { house.barcodes[it] } ?: house.preferredBarcode(p) }
        return ItemRow(
            id = item.id,
            listId = item.listId,
            name = product?.name ?: item.freeText.orEmpty(),
            family = house.familyName(product),
            productId = product?.id,
            amount = product?.let { p -> item.qty?.let { house.amount(p, Quantity.parse(it)) } },
            note = item.note,
            auto = item.source == "auto",
            inCart = item.inCart,
            brand = item.barcodeId?.let { house.barcodes[it]?.brand },
            // Por embalagem do código lido, mesmo que se tenha escrito por kg.
            price = item.price?.let { pricePer(it, item.pricePerQty, item.barcodeId?.let { id -> house.barcodes[id] }?.packQty?.let(Quantity::parse)).toString() },
            cartedBy = when {
                !item.inCart -> null
                item.cartedBy == me -> ""
                else -> item.cartedBy?.let { house.users[it]?.displayName }
            },
            highlight = refresh.highlights[item.id],
            why = line?.let { AutoWhy(shown(it.missing), shown(it.covered), shown(it.toBuy)) },
            pack = shown(pack?.packQty),
            packBrand = pack?.let { it.brand ?: it.label },
        )
    }

    private fun suggestions(house: House, live: List<ShoppingListItemDto>, query: String): List<Suggestion> {
        val text = query.trim().lowercase()
        if (text.isEmpty()) return emptyList()
        // Procura-se no nome com o da família, para "iogurte" mostrar também as variedades e "iogurte natural" a certa.
        return house.products.values
            .filter { !it.archived }
            .map { it to spokenName(it.name, house.familyName(it)).lowercase() }
            .filter { (_, name) -> text in name }
            .sortedWith(compareBy({ !it.second.startsWith(text) }, { it.second }))
            .take(5)
            .map { (product, _) ->
                val onList = live.firstOrNull { it.productId == product.id }?.let { house.shoppingLists[it.listId]?.name }
                Suggestion(product.id, product.name, house.familyName(product), onList)
            }
    }
}
