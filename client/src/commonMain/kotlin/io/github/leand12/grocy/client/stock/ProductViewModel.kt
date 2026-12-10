package io.github.leand12.grocy.client.stock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.Packs
import io.github.leand12.grocy.client.data.ShoppingLists
import io.github.leand12.grocy.client.data.Stock
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.baseAmount
import io.github.leand12.grocy.client.data.byPresence
import io.github.leand12.grocy.client.data.converter
import io.github.leand12.grocy.client.data.isFrozen
import io.github.leand12.grocy.client.data.isOpen
import io.github.leand12.grocy.client.data.lotsInUse
import io.github.leand12.grocy.client.data.onePack
import io.github.leand12.grocy.client.data.packOf
import io.github.leand12.grocy.client.data.packs
import io.github.leand12.grocy.client.data.placeOf
import io.github.leand12.grocy.client.data.preferredBarcode
import io.github.leand12.grocy.client.data.quantity
import io.github.leand12.grocy.client.data.quickAmount
import io.github.leand12.grocy.client.data.shownImageId
import io.github.leand12.grocy.client.data.storageOf
import io.github.leand12.grocy.client.data.total
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.lot_saved
import io.github.leand12.grocy.client.resources.stock_failed
import io.github.leand12.grocy.client.ui.DueTone
import io.github.leand12.grocy.client.ui.dueTone
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.stock.AdjustInput
import io.github.leand12.grocy.stock.ConsumeInput
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.LotInput
import io.github.leand12.grocy.stock.OpenInput
import io.github.leand12.grocy.stock.PurchaseInput
import io.github.leand12.grocy.stock.TransferInput
import io.github.leand12.grocy.units.Quantity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.serialization.Serializable

/** A ficha de um produto; [barcodeId] é o código lido, quando se chegou cá a ler a embalagem. */
@Serializable
data class ProductRoute(val id: String, val barcodeId: String? = null)

/** As ações da ficha (docs/fluxos.md, percurso 3). */
enum class ProductAction { Consume, Open, Purchase, Spoil, Move, Freeze, Thaw, Adjust, PutOnList }

/** A última ação usada, que aparece primeiro e em destaque: arrumar cinco compras é ler, tocar, ler, tocar. */
class LastAction {
    val value = MutableStateFlow(ProductAction.Consume)
}

/** Um botão da ficha; [amount] é quanto ele mexe ("Gastar 1 L"). */
data class ActionButton(val action: ProductAction, val amount: Amount?, val enabled: Boolean)

/**
 * Um lote da ficha, com o que o painel dele precisa: [quick] é o que "Gastar" tira dele, [pack] o que
 * "Abrir" abre, e [inDisplay] quanto tem na unidade em que se mostra, para começar o "Acertar". Um lote
 * [frozen], num congelador, mostra-se na unidade base (docs/fluxos.md, Regras comuns).
 */
data class LotLine(
    /**
     * O produto do lote; na ficha de um pai, pode ser uma variedade, e [variety] diz qual. Um lote do
     * próprio pai, numa família, é de [unknownVariety] (a batata da horta).
     */
    val productId: String,
    val variety: String?,
    val unknownVariety: Boolean = false,
    val id: String,
    val amount: Amount?,
    val opened: Boolean,
    val frozen: Boolean = false,
    val location: String?,
    val dueDate: String?,
    val tone: DueTone?,
    val quick: Amount? = null,
    val pack: Amount? = null,
    val inDisplay: Quantity? = null,
    val locationId: String? = null,
    val purchasedOn: String? = null,
    val storeId: String? = null,
    val store: String? = null,
    val barcodeId: String? = null,
    val brand: String? = null,
    val note: String? = null,
    /** A imagem da embalagem do lote ou, sem ela, a mostrada do produto dele. */
    val imageId: String? = null,
)

/**
 * Uma embalagem que se pode escolher para um lote: a marca e a descrição, o conteúdo e o código. Há
 * marcas com várias embalagens (a Super Bock mini e a de 33 cl), por isso o nome sozinho não chega.
 */
data class BrandChoice(val id: String, val name: String, val pack: Amount?, val code: String)

/** As ações de um toque no painel de um lote; mudar de sítio, acertar e editar abrem outro painel. */
enum class LotAction { Consume, Open, Freeze, Thaw, Spoil }

/** Os campos de um lote que se corrigem (docs/stock.md, Editar um lote). */
data class LotEdit(val productId: String, val dueDate: LocalDate?, val purchasedOn: LocalDate?, val storeId: String?, val barcodeId: String?, val note: String)

/** Uma localização para onde mudar; [possible] é false se já estiver tudo lá. [storage] é o tipo de armazenamento. */
data class Place(val id: String, val name: String, val possible: Boolean, val storage: String = Storage.AMBIENT)

data class Choice(val id: String, val name: String)

data class ProductUi(
    val loaded: Boolean = false,
    val name: String = "",
    val presence: Boolean = false,
    val inStock: Boolean = false,
    val total: Amount? = null,
    /** O total em embalagens inteiras, quando se conta assim. */
    val packs: Packs? = null,
    val opened: Amount? = null,
    /** Quanto está congelado, na unidade base, que se conta à parte de [total] e de [packs]. */
    val frozen: Amount? = null,
    val minimum: Amount? = null,
    val keepInStock: Boolean = false,
    val category: String? = null,
    /** O pai de uma variedade, para a ficha ligar a ele. */
    val parentId: String? = null,
    val parentName: String? = null,
    /** A embalagem lida, ou a preferida: a marca, o conteúdo e o código. */
    val brand: String? = null,
    val pack: Amount? = null,
    val code: String? = null,
    /** A imagem da embalagem lida ou, sem ela, a imagem mostrada do produto. */
    val imageId: String? = null,
    /** Pela ordem em que aparecem; a primeira é a última usada, se se puder usar. */
    val actions: List<ActionButton> = emptyList(),
    /** A lista em que o produto já está, se estiver. */
    val onList: String? = null,
    val lots: List<LotLine> = emptyList(),
    /** O que "Mudar de sítio" leva, e para onde. */
    val moving: Amount? = null,
    val places: List<Place> = emptyList(),
    val lists: List<Choice> = emptyList(),
    /**
     * Para corrigir um lote: as lojas, os produtos da família (vazio fora de uma família), e as marcas de
     * cada um deles (os códigos), porque reclassificar muda as marcas que servem.
     */
    val stores: List<Choice> = emptyList(),
    val family: List<Choice> = emptyList(),
    val brands: Map<String, List<BrandChoice>> = emptyMap(),
    /** As unidades que convertem para o produto, para gastar outra quantidade. */
    val units: List<UnitDto> = emptyList(),
    val displayUnit: UnitDto? = null,
    /** A unidade base, em que se acerta um lote congelado. */
    val baseUnit: UnitDto? = null,
    /** Quanto há, na unidade de visualização, para começar o "Acertar". */
    val totalInDisplay: Quantity? = null,
    /**
     * Para "Comprar outra quantidade": o sítio de uma compra (o do código lido, se ele disser como se arruma,
     * ou o da regra do produto) e a validade em cada tipo de armazenamento, já com a herança: escolher outro
     * sítio propõe a do tipo dele (docs/modelo-de-dados.md, Armazenamento).
     */
    val defaultLocationId: String? = null,
    val dueByStorage: Map<String, LocalDate?> = emptyMap(),
    /** Os atalhos "Congelar" e "Descongelar" só existem se a casa tiver um congelador e um frigorífico. */
    val hasFreezer: Boolean = false,
    val hasFridge: Boolean = false,
    val online: Boolean = true,
    val busy: Boolean = false,
)

/** O resultado de gastar outra quantidade. */
sealed interface OtherCheck {
    data object Ok : OtherCheck
    data object Invalid : OtherCheck
    data class TooMuch(val available: Amount?) : OtherCheck
}

private class ProductInputs(val house: House?, val online: Boolean, val busy: Boolean, val last: ProductAction)

/** A ficha rápida de um produto: quanto há, os lotes e as ações, a partir do Hoje, da Despensa ou de um código lido. */
class ProductViewModel(
    private val route: ProductRoute,
    private val store: HouseStore,
    stock: Stock,
    private val lists: ShoppingLists,
    private val last: LastAction,
    connectivity: Connectivity,
) : ViewModel() {
    val actions = StockActions(stock, viewModelScope)

    val state: StateFlow<ProductUi> = combine(store.house, connectivity.online, actions.busy, last.value) { house, online, busy, last ->
        build(ProductInputs(house, online, busy, last))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProductUi())

    /** As ações de um toque; mudar de sítio, acertar e pôr na lista abrem um painel. */
    fun act(action: ProductAction) {
        val (house, product) = current() ?: return
        val lots = house.lotsInUse(product.id)
        when (action) {
            ProductAction.Consume, ProductAction.Spoil -> {
                val spoiled = action == ProductAction.Spoil
                val first = lots.firstOrNull() ?: return
                val input = if (product.byPresence) {
                    ConsumeInput(product.id, spoiled = spoiled)
                } else {
                    ConsumeInput(product.id, qty = house.quickAmount(product, first)?.toString(), lotId = first.id, spoiled = spoiled)
                }
                actions.run { consume(input) }
            }
            ProductAction.Open -> {
                val closed = lots.firstOrNull { !it.isOpen } ?: return
                actions.run { open(OpenInput(product.id, lotId = closed.id)) }
            }
            ProductAction.Purchase -> actions.run { purchase(PurchaseInput(product.id, barcodeId = route.barcodeId)) }
            // Atalhos de mudar de sítio: o que o botão rápido mexe, do primeiro lote fora do congelador para o
            // congelador da casa, ou do primeiro dentro dele para o frigorífico. Por presença, o lote inteiro.
            ProductAction.Freeze, ProductAction.Thaw -> {
                val freeze = action == ProductAction.Freeze
                val place = house.placeOf(if (freeze) Storage.FREEZER else Storage.FRIDGE) ?: return
                val lot = lots.firstOrNull { house.isFrozen(it) != freeze } ?: return
                val qty = if (product.byPresence) null else house.quickAmount(product, lot)
                actions.run { transfer(TransferInput(product.id, place.id, qty = qty?.toString(), lotId = lot.id)) }
            }
            ProductAction.Move, ProductAction.Adjust, ProductAction.PutOnList -> return
        }
        last.value.value = action
    }

    /** Muda o que o botão rápido mexe (1 embalagem) para [locationId]; por presença, muda tudo. */
    fun moveTo(locationId: String) {
        val (house, product) = current() ?: return
        val input = if (product.byPresence) {
            TransferInput(product.id, locationId)
        } else {
            val lot = house.lotsInUse(product.id).firstOrNull { it.locationId != locationId } ?: return
            TransferInput(product.id, locationId, qty = house.quickAmount(product, lot)?.toString(), lotId = lot.id)
        }
        actions.run { transfer(input) }
        last.value.value = ProductAction.Move
    }

    /** Acerta para [text] na unidade de visualização. Devolve false se não for um número. */
    fun adjust(text: String): Boolean {
        val (_, product) = current() ?: return true
        val value = parse(text)?.takeIf { it >= Quantity.ZERO } ?: return false
        actions.run { adjust(AdjustInput(product.id, qty = value.toString(), unitId = product.displayUnitId)) }
        last.value.value = ProductAction.Adjust
        return true
    }

    fun adjustPresence(present: Boolean) {
        val (_, product) = current() ?: return
        actions.run { adjust(AdjustInput(product.id, present = present)) }
        last.value.value = ProductAction.Adjust
    }

    /** Gasta (ou deita fora) [text] em [unitId], pela ordem de uso. */
    fun consumeOther(text: String, unitId: String, spoiled: Boolean): OtherCheck {
        val (house, product) = current() ?: return OtherCheck.Ok
        val value = parse(text)?.takeIf { it > Quantity.ZERO } ?: return OtherCheck.Invalid
        val base = house.converter(product).toBase(value, unitId)?.takeIf { it > Quantity.ZERO } ?: return OtherCheck.Invalid
        val total = house.total(product.id)
        if (base > total) return OtherCheck.TooMuch(house.amount(product, total))
        actions.run { consume(ConsumeInput(product.id, qty = value.toString(), unitId = unitId, spoiled = spoiled)) }
        return OtherCheck.Ok
    }

    /**
     * Compra [text] em [unitId], com a validade e o sítio escolhidos: serve também para o que não tem
     * código, como os legumes da horta, e para o que já vem congelado, comprado para o congelador. Sem
     * [dueDate], o servidor usa a do tipo de armazenamento do sítio, se tiver.
     */
    fun purchaseOther(text: String, unitId: String, dueDate: LocalDate?, locationId: String?): Boolean {
        val (house, product) = current() ?: return true
        val value = parse(text)?.takeIf { it > Quantity.ZERO } ?: return false
        house.converter(product).toBase(value, unitId)?.takeIf { it > Quantity.ZERO } ?: return false
        val input = PurchaseInput(
            product.id,
            qty = value.toString(),
            unitId = unitId,
            dueDate = dueDate?.toString(),
            locationId = locationId,
        )
        actions.run { purchase(input) }
        return true
    }

    /**
     * As ações do painel de um lote, só sobre ele, mesmo que a ordem de uso escolhesse outro: gastar tira o
     * que o botão rápido mostra, e deitar fora tira o lote inteiro, como no "Hoje". Por presença, acabou.
     */
    fun actOnLot(lotId: String, action: LotAction) {
        val (house, product) = current() ?: return
        val lot = house.lots[lotId] ?: return
        when (action) {
            LotAction.Consume -> {
                val qty = if (product.byPresence) null else house.quickAmount(product, lot)
                actions.run { consume(ConsumeInput(product.id, qty = qty?.toString(), lotId = lot.id)) }
            }
            LotAction.Open -> actions.run { open(OpenInput(product.id, lotId = lot.id)) }
            // O lote inteiro, para o congelador ou para o frigorífico da casa.
            LotAction.Freeze, LotAction.Thaw -> {
                val place = house.placeOf(if (action == LotAction.Freeze) Storage.FREEZER else Storage.FRIDGE) ?: return
                actions.run { transfer(TransferInput(product.id, place.id, lotId = lot.id)) }
            }
            LotAction.Spoil -> actions.run { consume(ConsumeInput(product.id, lotId = lot.id, spoiled = true)) }
        }
    }

    /** Muda o lote inteiro para [locationId]. */
    fun moveLot(lotId: String, locationId: String) {
        val (_, product) = current() ?: return
        actions.run { transfer(TransferInput(product.id, locationId, lotId = lotId)) }
    }

    /** Acerta o lote para [text] na unidade em que se mostra (num congelado, a base). Devolve false se não for um número. */
    fun adjustLot(lotId: String, text: String): Boolean {
        val (house, product) = current() ?: return true
        val value = parse(text)?.takeIf { it >= Quantity.ZERO } ?: return false
        val unitId = if (house.lots[lotId]?.let { house.isFrozen(it) } == true) null else product.displayUnitId
        actions.run { adjust(AdjustInput(product.id, lotId = lotId, qty = value.toString(), unitId = unitId)) }
        return true
    }

    /** Corrige o lote. A quantidade, o sítio e a abertura mudam só pelas operações. */
    fun editLot(lotId: String, edit: LotEdit) {
        val input = LotInput(
            dueDate = edit.dueDate?.toString(),
            purchasedOn = edit.purchasedOn?.toString(),
            storeId = edit.storeId,
            barcodeId = edit.barcodeId,
            note = edit.note.trim().ifEmpty { null },
            productId = edit.productId,
        )
        actions.save(Res.string.lot_saved) { editLot(lotId, input) }
    }

    /** Sem quantidade: conta como uma embalagem. Funciona sem rede, como o resto da lista. */
    fun putOnList(listId: String) {
        val (house, product) = current() ?: return
        val name = house.shoppingLists[listId]?.name ?: return
        viewModelScope.launch {
            val event = try {
                lists.addItem(listId, productId = product.id)
                StockEvent.Listed(name)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                StockEvent.Failed(Res.string.stock_failed)
            }
            actions.send(event)
        }
        last.value.value = ProductAction.PutOnList
    }

    /**
     * O sítio de uma compra, como no servidor (docs/stock.md, Comprar): o do código lido, se ele disser como
     * se arruma (o da regra do produto, se for desse tipo, ou senão o sítio desse tipo); senão, o da regra.
     */
    private fun purchasePlace(house: House, product: ProductDto): String? {
        val rule = house.tree.location(product.id, LotEvent.PURCHASE).value
        val storage = route.barcodeId?.let { house.barcodes[it]?.storage } ?: return rule
        return rule?.takeIf { house.storageOf(it) == storage } ?: house.placeOf(storage)?.id ?: rule
    }

    private fun current(): Pair<House, ProductDto>? {
        val house = store.house.value ?: return null
        return house to (house.products[route.id] ?: return null)
    }

    private fun build(inputs: ProductInputs): ProductUi {
        val house = inputs.house ?: return ProductUi()
        val product = house.products[route.id] ?: return ProductUi(loaded = true)
        val lots = house.lotsInUse(product.id)
        val today = today()
        val presence = product.byPresence
        val stocked = lots.isNotEmpty()
        val first = lots.firstOrNull()
        val closed = lots.firstOrNull { !it.isOpen }
        // O que o botão rápido mexe, na unidade em que o lote se mostra.
        fun quickOf(lot: LotDto?) = lot?.let { house.quickAmount(product, it)?.let { qty -> house.amount(product, it, qty) } }
        val quick = quickOf(first)
        val fresh = lots.firstOrNull { !house.isFrozen(it) }
        val frozenLot = lots.firstOrNull { house.isFrozen(it) }
        val freezer = house.placeOf(Storage.FREEZER)
        val fridge = house.placeOf(Storage.FRIDGE)
        val offline = !inputs.online
        val onList = house.shoppingListItems.values.firstOrNull { it.productId == product.id && it.appliedBatchId == null }
        val buttons = buildList {
            if (presence) {
                add(ActionButton(ProductAction.Consume, null, !offline && stocked))
                add(ActionButton(ProductAction.Purchase, null, !offline))
            } else {
                add(ActionButton(ProductAction.Consume, quick, !offline && quick != null))
                add(ActionButton(ProductAction.Open, closed?.let { lot -> house.packOf(product, lot)?.let { house.amount(product, lot, it) } }, !offline && closed != null))
                add(ActionButton(ProductAction.Purchase, house.onePack(product, route.barcodeId)?.let { house.amount(product, it) }, !offline))
                add(ActionButton(ProductAction.Spoil, quick, !offline && quick != null))
                add(ActionButton(ProductAction.Move, null, !offline && stocked))
            }
            // Só com um congelador na casa; descongelar, com um frigorífico e alguma coisa congelada.
            if (freezer != null) add(ActionButton(ProductAction.Freeze, quickOf(fresh).takeIf { !presence }, !offline && fresh != null))
            if (fridge != null && frozenLot != null) add(ActionButton(ProductAction.Thaw, quickOf(frozenLot).takeIf { !presence }, !offline))
            add(ActionButton(ProductAction.Adjust, null, !offline))
            add(ActionButton(ProductAction.PutOnList, null, onList == null))
        }
        val favorite = buttons.indexOfFirst { it.action == inputs.last && it.enabled }
        val ordered = if (favorite > 0) listOf(buttons[favorite]) + buttons.filterIndexed { i, _ -> i != favorite } else buttons
        val barcode = route.barcodeId?.let { house.barcodes[it] } ?: house.preferredBarcode(product)
        val converter = house.converter(product)
        // A família do produto, o pai primeiro; vazia num produto sem pai nem variedades.
        val family = house.tree.familyOf(product.id).takeIf { it.size > 1 }.orEmpty()
        val total = house.total(product.id)
        fun sum(of: List<LotDto>) = of.fold(Quantity.ZERO) { sum, lot -> sum + (lot.quantity ?: Quantity.ZERO) }
        val opened = sum(lots.filter { it.isOpen })
        val frozen = sum(lots.filter { house.isFrozen(it) })
        val notFrozen = total - frozen
        return ProductUi(
            loaded = true,
            name = product.name,
            presence = presence,
            inStock = stocked,
            total = if (presence || notFrozen == Quantity.ZERO) null else house.amount(product, notFrozen),
            packs = if (presence) null else house.packs(product, lots),
            opened = if (presence || opened == Quantity.ZERO) null else house.amount(product, opened),
            frozen = if (presence || frozen == Quantity.ZERO) null else house.baseAmount(product, frozen),
            minimum = product.minStock?.let { house.amount(product, Quantity.parse(it)) },
            keepInStock = product.keepInStock,
            category = house.tree.categoryOf(product.id)?.let { house.categories[it]?.name },
            parentId = product.parentId,
            parentName = product.parentId?.let { house.products[it]?.name },
            brand = barcode?.brand,
            pack = barcode?.packQty?.let { house.amount(product, Quantity.parse(it)) },
            code = barcode?.code,
            imageId = route.barcodeId?.let { house.barcodes[it]?.imageId } ?: house.shownImageId(product),
            actions = ordered,
            onList = onList?.let { house.shoppingLists[it.listId]?.name },
            lots = lots.map { lot ->
                val barcode = lot.barcodeId?.let { house.barcodes[it] }
                LotLine(
                    id = lot.id,
                    productId = lot.productId,
                    variety = lot.productId.takeIf { it != product.id }?.let { house.products[it]?.name },
                    unknownVariety = lot.productId == product.id && product.parentId == null && family.isNotEmpty(),
                    amount = lot.quantity?.let { house.amount(product, lot, it) },
                    opened = lot.isOpen,
                    frozen = house.isFrozen(lot),
                    location = lot.locationId?.let { house.locations[it]?.name },
                    dueDate = lot.dueDate,
                    tone = dueTone(lot.dueDate, today, house.settings.dueSoonDays),
                    quick = quickOf(lot),
                    pack = house.packOf(product, lot)?.let { house.amount(product, lot, it) },
                    inDisplay = lot.quantity?.let { if (house.isFrozen(lot)) it else converter.fromBase(it, product.displayUnitId) },
                    locationId = lot.locationId,
                    purchasedOn = lot.purchasedOn,
                    storeId = lot.storeId,
                    store = lot.storeId?.let { house.stores[it]?.name },
                    barcodeId = lot.barcodeId,
                    brand = barcode?.let { brandText(it) },
                    note = lot.note,
                    imageId = barcode?.imageId ?: house.products[lot.productId]?.let { house.shownImageId(it) },
                )
            },
            moving = if (presence) null else quick,
            places = house.locations.values.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })).map { location ->
                Place(location.id, location.name, lots.any { it.locationId != location.id }, house.storageOf(location.id))
            },
            lists = house.shoppingLists.values.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })).map { Choice(it.id, it.name) },
            stores = house.stores.values.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })).map { Choice(it.id, it.name) },
            family = family.map { Choice(it, house.products[it]?.name.orEmpty()) },
            brands = (family.ifEmpty { listOf(product.id) }).associateWith { id ->
                house.barcodes.values.filter { it.productId == id }.sortedBy { brandText(it).lowercase() }.map { barcode ->
                    val owner = house.products[barcode.productId]
                    BrandChoice(barcode.id, brandText(barcode), barcode.packQty?.let { qty -> owner?.let { house.amount(it, Quantity.parse(qty)) } }, barcode.code)
                }
            },
            units = house.units.values.filter { converter.isConvertible(it.id) }.sortedWith(compareBy({ it.sortOrder }, { it.name })),
            displayUnit = house.units[product.displayUnitId],
            baseUnit = house.units.values.firstOrNull { it.isBase && it.dimension == product.dimension },
            totalInDisplay = converter.fromBase(total, product.displayUnitId),
            defaultLocationId = purchasePlace(house, product),
            dueByStorage = Storage.all.associateWith { storage -> house.tree.dueDays(product.id, storage).value?.let { today.plus(DatePeriod(days = it)) } },
            hasFreezer = freezer != null,
            hasFridge = fridge != null,
            online = inputs.online,
            busy = inputs.busy,
        )
    }
}

/** Como uma embalagem aparece num lote: a marca e a descrição ("Mimosa · 1 L"), ou o código, se não tiver nenhuma. */
private fun brandText(barcode: BarcodeDto): String = listOfNotNull(barcode.brand, barcode.label).joinToString(" · ").ifEmpty { barcode.code }

/** "1,5" ou "1.5"; null se não for um número com até 3 casas decimais. */
internal fun parse(text: String): Quantity? = runCatching { Quantity.parse(text.trim().replace(',', '.')) }.getOrNull()
