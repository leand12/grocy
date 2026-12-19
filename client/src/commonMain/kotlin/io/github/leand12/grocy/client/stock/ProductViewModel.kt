package io.github.leand12.grocy.client.stock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.catalog.catalogError
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.CatalogEditor
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.Packs
import io.github.leand12.grocy.client.data.ShoppingLists
import io.github.leand12.grocy.client.data.Stock
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.baseAmount
import io.github.leand12.grocy.client.data.byPresence
import io.github.leand12.grocy.client.data.consumeGroups
import io.github.leand12.grocy.client.data.converter
import io.github.leand12.grocy.client.data.isFrozen
import io.github.leand12.grocy.client.data.isOpen
import io.github.leand12.grocy.client.data.lotsInUse
import io.github.leand12.grocy.client.data.onePack
import io.github.leand12.grocy.client.data.openGroups
import io.github.leand12.grocy.client.data.packOf
import io.github.leand12.grocy.client.data.packs
import io.github.leand12.grocy.client.data.packsToBuy
import io.github.leand12.grocy.client.data.placeOf
import io.github.leand12.grocy.client.data.pricePer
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
import io.github.leand12.grocy.money.Money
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
enum class ProductAction { Consume, Open, Purchase, Spoil, Move, Adjust, PutOnList }

/** A última ação usada, que aparece primeiro e em destaque: arrumar cinco compras é ler, tocar, ler, tocar. */
class LastAction {
    val value = MutableStateFlow(ProductAction.Consume)
}

/**
 * Um botão da ficha; [amount] é quanto ele mexe ("Gastar 1 L"), e [brand] a marca do que se compra, quando
 * o botão compra logo uma embalagem ("Comprar Mimosa 1 L").
 */
data class ActionButton(val action: ProductAction, val amount: Amount?, val enabled: Boolean, val brand: String? = null)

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
    /** [amount] em embalagens, como na Despensa, quando se conta assim ("2 × 1 L", "🔓 600 ml"). */
    val packs: Packs? = null,
    val opened: Boolean,
    /** O tipo de armazenamento do sítio do lote, que é o estado dele: num congelador, está congelado. */
    val storage: String = Storage.AMBIENT,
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
    /** O código e o conteúdo da embalagem, que só se juntam a [brand] quando é preciso para a distinguir (packTitles). */
    val code: String? = null,
    val content: Amount? = null,
    val note: String? = null,
    /** A imagem da embalagem do lote ou, sem ela, a mostrada do produto dele. */
    val imageId: String? = null,
    /** O preço por [priceBasis]: uma embalagem do código do lote ou, sem ela, o que o lote tem agora. */
    val price: Money? = null,
    val priceBasis: Amount? = null,
    /** O preço como está guardado, para voltar igual se não se mexer nele no Editar. */
    val storedPrice: String? = null,
    val storedPricePerQty: String? = null,
    /** O que o lote tem, na unidade base: a base do preço num lote sem embalagem. */
    val qty: Quantity? = null,
) {
    val frozen: Boolean get() = storage == Storage.FREEZER

    /** O nome da embalagem do lote, para a lista dos lotes; null sem embalagem. */
    val label: PackLabel? get() = brand?.let { PackLabel(it, barcodeId, code, content) }
}

/**
 * Uma embalagem que se pode escolher para um lote: a marca e a descrição, o conteúdo e o código. Há
 * marcas com várias embalagens (a Super Bock mini e a de 33 cl), por isso o nome sozinho não chega.
 * [packQty] é o conteúdo na unidade base, a que se refere o preço da embalagem.
 */
data class BrandChoice(val id: String, val name: String, val pack: Amount?, val code: String, val packQty: Quantity? = null)

/**
 * O nome de uma embalagem numa lista: a marca e a descrição, e o conteúdo e o código, que só se juntam ao nome
 * quando é preciso para a distinguir das outras (packTitles). Sem código, [barcodeId] é null e o nome é o do produto.
 */
data class PackLabel(val name: String, val barcodeId: String?, val code: String?, val pack: Amount?)

/**
 * Uma embalagem que "Comprar" oferece (docs/fluxos.md, percurso 3): a marca e a descrição, o conteúdo e a
 * imagem. Na ficha de um pai, pode ser de uma variedade, e [variety] diz qual; o lote fica no produto dela
 * ([productId]). Para "Comprar outra quantidade", o conteúdo na unidade base ([packQty]) e o sítio e a validade
 * que se propõem com ela, já com as regras do produto dela.
 */
data class PackChoice(
    val barcodeId: String,
    val name: String,
    val pack: Amount?,
    val imageId: String?,
    val code: String,
    val variety: String? = null,
    val productId: String = "",
    val packQty: Quantity? = null,
    val locationId: String? = null,
    val dueByStorage: Map<String, LocalDate?> = emptyMap(),
) {
    val label: PackLabel get() = PackLabel(name, barcodeId, code, pack)
}

/**
 * Um grupo de lotes que se distingue na mão, para "Gastar", "Deitar fora" e "Abrir" perguntarem de onde
 * (docs/fluxos.md, percurso 3). Mostra-se como um lote da ficha: o título é quanto há, em embalagens ([packs]),
 * como na Despensa, ou, sem embalagens inteiras, no total ([amount]); por baixo, a variedade, o sítio e a
 * embalagem ([name], null sem código). [lotId] é o primeiro pela ordem de uso, onde a ação mexe, e [moves] o que
 * mexe nele. [brand] vai no botão.
 */
data class LotChoice(
    val lotId: String,
    val name: String?,
    val brand: String?,
    /** Na ficha de um pai, a variedade do grupo; os lotes do próprio pai são de [unknownVariety]. */
    val variety: String?,
    val unknownVariety: Boolean,
    val barcodeId: String?,
    val code: String?,
    /** O conteúdo de uma embalagem do grupo, para o distinguir de outra embalagem com o mesmo nome. */
    val pack: Amount?,
    val packs: Packs?,
    val amount: Amount?,
    val moves: Amount?,
    val opened: Boolean,
    val storage: String,
    val location: String?,
    val dueDate: String?,
    val tone: DueTone?,
) {
    val label: PackLabel? get() = name?.let { PackLabel(it, barcodeId, code, pack) }
}

/** As ações de um toque no painel de um lote; mudar de sítio, acertar e editar abrem outro painel. */
enum class LotAction { Consume, Open, Spoil }

/**
 * Os campos de um lote que se corrigem (docs/stock.md, Editar um lote). O preço vai como a API o
 * guarda: [price] por [pricePerQty], ou como estava, se não se mexeu nele.
 */
data class LotEdit(
    val productId: String,
    val dueDate: LocalDate?,
    val purchasedOn: LocalDate?,
    val storeId: String?,
    val barcodeId: String?,
    val note: String,
    val price: String? = null,
    val pricePerQty: String? = null,
)

/**
 * Os lotes da ficha que se distinguem na mão (docs/fluxos.md, percurso 3): o mesmo produto e a mesma embalagem,
 * num sítio. [lots] vêm pela ordem de uso, e o primeiro dá a validade e o nome da embalagem. Quanto há conta-se
 * em [packs] ou, fora das embalagens, em [amount].
 */
data class LotGroup(val key: String, val lots: List<LotLine>, val packs: Packs?, val amount: Amount?) {
    val first: LotLine get() = lots.first()
}

/**
 * Uma secção dos lotes da ficha: um sítio, com o tipo de armazenamento e o total dele, e os grupos que lá estão.
 * [locationId] null são os lotes sem sítio.
 */
data class LotSection(val locationId: String?, val name: String?, val storage: String, val total: Amount?, val groups: List<LotGroup>)

/** Uma localização para onde mudar; [possible] é false se já estiver tudo lá. [storage] é o tipo de armazenamento. */
data class Place(val id: String, val name: String, val possible: Boolean, val storage: String = Storage.AMBIENT)

data class Choice(val id: String, val name: String)

/** Um produto da família na lista do título da ficha: o pai ("Todas", com o total da família) ou uma variedade. */
data class FamilyMember(val id: String, val name: String, val total: Amount?)

/**
 * Uma embalagem que "Acertar" pode contar (docs/fluxos.md, percurso 3): o nome, o conteúdo e quantas há agora
 * ([current], em embalagens, com uma parte se houver uma aberta). Em "Todas", [variety] diz de que variedade é.
 */
data class AdjustPack(val barcodeId: String, val name: String, val pack: Amount?, val current: Quantity, val variety: String? = null)

data class ProductUi(
    val loaded: Boolean = false,
    /** O produto do separador aberto. */
    val id: String = "",
    val name: String = "",
    /**
     * Numa família, o nome do pai, que vai no título, e a lista do título: "Todas" (o pai) e as variedades, cada uma
     * com o total (docs/fluxos.md, percurso 3). Numa variedade, [familyTotal] é o da família toda.
     */
    val familyName: String? = null,
    val members: List<FamilyMember> = emptyList(),
    val familyTotal: Amount? = null,
    val presence: Boolean = false,
    val inStock: Boolean = false,
    /** Com [packs], o total de tudo; sem elas, o que está fora do congelador. */
    val total: Amount? = null,
    /** Quanto há em embalagens, uma linha por tamanho, quando se conta assim (docs/fluxos.md, Em embalagens). */
    val packs: Packs? = null,
    /** O aberto e o congelado contam-se à parte só sem [packs]; o congelado na unidade base. */
    val opened: Amount? = null,
    val frozen: Amount? = null,
    val minimum: Amount? = null,
    /** Há menos do que o [minimum]: o produto está em "Falta em casa" (num pai, conta a família). */
    val belowMinimum: Boolean = false,
    val keepInStock: Boolean = false,
    val category: String? = null,
    /** A embalagem lida, ou a preferida: a marca, o conteúdo e o código. */
    val brand: String? = null,
    val pack: Amount? = null,
    val code: String? = null,
    /** A imagem da embalagem lida ou, sem ela, a imagem mostrada do produto. */
    val imageId: String? = null,
    /** Pela ordem em que aparecem; a primeira é a última usada, se se puder usar. */
    val actions: List<ActionButton> = emptyList(),
    /**
     * As embalagens que "Comprar" oferece, a última comprada primeiro. [buysPack] diz se o botão compra logo
     * uma: a do código lido, ou a única do produto. Senão, com embalagens, o botão abre a escolha.
     */
    val packChoices: List<PackChoice> = emptyList(),
    val buysPack: Boolean = false,
    /**
     * De onde "Gastar" e "Deitar fora" tiram, e o que "Abrir" abre: um grupo por embalagem e sítio, pela ordem de
     * uso. Com um só, o botão age logo e diz a embalagem; com mais, pergunta.
     */
    val consumeChoices: List<LotChoice> = emptyList(),
    val openChoices: List<LotChoice> = emptyList(),
    /** A lista em que o produto já está, se estiver. */
    val onList: String? = null,
    val lots: List<LotLine> = emptyList(),
    /** Os lotes em grupos e em secções por sítio; em "Todas", os da família. */
    val lotSections: List<LotSection> = emptyList(),
    /** O código lido, se for do separador aberto: "Comprar outra quantidade" começa nele. */
    val scannedPack: String? = null,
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
    /** O que "Acertar" pode contar à parte: os lotes de cada código, e os sem código, na unidade de visualização. */
    val adjustPacks: List<AdjustPack> = emptyList(),
    val looseInDisplay: Quantity? = null,
    /**
     * Para "Comprar outra quantidade": o sítio de uma compra (o do código lido, se ele disser como se arruma,
     * ou o da regra do produto) e a validade em cada tipo de armazenamento, já com a herança: escolher outro
     * sítio propõe a do tipo dele (docs/modelo-de-dados.md, Armazenamento).
     */
    val defaultLocationId: String? = null,
    val dueByStorage: Map<String, LocalDate?> = emptyMap(),
    val online: Boolean = true,
    val busy: Boolean = false,
) {
    /** "Comprar" abre a escolha das embalagens, em vez de comprar logo. */
    val choosePack: Boolean get() = !buysPack && packChoices.isNotEmpty()

    /** "Gastar" e "Deitar fora" perguntam de onde; "Abrir", o quê. */
    val chooseConsume: Boolean get() = consumeChoices.size > 1
    val chooseOpen: Boolean get() = openChoices.size > 1
}

/** O resultado de gastar outra quantidade. */
sealed interface OtherCheck {
    data object Ok : OtherCheck
    data object Invalid : OtherCheck
    data class TooMuch(val available: Amount?) : OtherCheck
}

private class ProductInputs(val house: House?, val online: Boolean, val busy: Boolean, val last: ProductAction, val selected: String)

/** A ficha rápida de um produto: quanto há, os lotes e as ações, a partir do Hoje, da Despensa ou de um código lido. */
class ProductViewModel(
    private val route: ProductRoute,
    private val store: HouseStore,
    stock: Stock,
    private val lists: ShoppingLists,
    private val last: LastAction,
    connectivity: Connectivity,
    private val catalog: CatalogEditor,
) : ViewModel() {
    val actions = StockActions(stock, viewModelScope)

    // O separador aberto, numa família (docs/fluxos.md, percurso 3): começa no produto da rota.
    private val selected = MutableStateFlow(route.id)

    val state: StateFlow<ProductUi> = combine(store.house, connectivity.online, actions.busy, last.value, selected) { house, online, busy, last, id ->
        build(ProductInputs(house, online, busy, last, id))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProductUi())

    /** As ações de um toque; mudar de sítio, acertar e pôr na lista abrem um painel. */
    fun act(action: ProductAction) {
        val (house, product) = current() ?: return
        val lots = house.lotsInUse(product.id)
        when (action) {
            // Por presença, acaba tudo. Por quantidade, com mais de um grupo de lotes, o ecrã pergunta de onde (actFrom).
            ProductAction.Consume, ProductAction.Spoil -> {
                if (!product.byPresence) {
                    house.consumeGroups(product.id).singleOrNull()?.let { actFrom(action, it.first().id) }
                    return
                }
                if (lots.isEmpty()) return
                actions.run { consume(ConsumeInput(product.id, spoiled = action == ProductAction.Spoil)) }
            }
            ProductAction.Open -> {
                house.openGroups(product.id).singleOrNull()?.let { actFrom(action, it.first().id) }
                return
            }
            // Com embalagens e sem uma certa, o ecrã abre a escolha (purchasePack); sem nenhuma, 1 unidade de visualização.
            ProductAction.Purchase -> {
                val pack = directPack(house, product)
                if (pack == null && house.packsToBuy(product).isNotEmpty()) return
                actions.run { purchase(PurchaseInput(pack?.productId ?: product.id, barcodeId = pack?.id)) }
            }
            ProductAction.Move, ProductAction.Adjust, ProductAction.PutOnList -> return
        }
        last.value.value = action
    }

    /**
     * Gasta, deita fora ou abre a partir de [lotId], o primeiro do grupo escolhido (docs/fluxos.md, percurso 3):
     * gastar e deitar fora tiram dele o que o botão rápido tira, e abrir abre uma embalagem.
     */
    fun actFrom(action: ProductAction, lotId: String) {
        val (house, product) = current() ?: return
        val lot = house.lots[lotId] ?: return
        when (action) {
            ProductAction.Consume, ProductAction.Spoil -> {
                val input = ConsumeInput(product.id, qty = house.quickAmount(product, lot)?.toString(), lotId = lot.id, spoiled = action == ProductAction.Spoil)
                actions.run { consume(input) }
            }
            ProductAction.Open -> actions.run { open(OpenInput(product.id, lotId = lot.id)) }
            else -> return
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

    /**
     * Acerta só uma parte (docs/fluxos.md, percurso 3): os lotes de [barcodeId], com [text] em embalagens (com uma
     * parte, se houver uma aberta), ou, sem ele, os lotes sem código, na unidade de visualização.
     */
    fun adjustPart(barcodeId: String?, text: String): Boolean {
        val (house, product) = current() ?: return true
        val value = parse(text)?.takeIf { it >= Quantity.ZERO } ?: return false
        val input = if (barcodeId != null) {
            val pack = house.barcodes[barcodeId]?.packQty?.let(Quantity::parse)?.takeIf { it > Quantity.ZERO } ?: return false
            val base = house.units.values.firstOrNull { it.isBase && it.dimension == product.dimension } ?: return false
            val qty = Quantity(pack.milli * value.milli / Quantity.ONE.milli)
            AdjustInput(product.id, qty = qty.toString(), unitId = base.id, barcodeId = barcodeId)
        } else {
            AdjustInput(product.id, qty = value.toString(), unitId = product.displayUnitId, withoutBarcode = true)
        }
        actions.run { adjust(input) }
        last.value.value = ProductAction.Adjust
        return true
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
     * Compra uma embalagem do código escolhido na lista das embalagens. Numa variedade, o lote fica nela,
     * mesmo vindo da ficha do pai, porque o código diz qual é.
     */
    fun purchasePack(barcodeId: String) {
        val barcode = store.house.value?.barcodes?.get(barcodeId) ?: return
        actions.run { purchase(PurchaseInput(barcode.productId, barcodeId = barcode.id)) }
        last.value.value = ProductAction.Purchase
    }

    /**
     * Compra [text] em [unitId], com a validade e o sítio escolhidos: serve também para o que não tem
     * código, como os legumes da horta, e para o que já vem congelado, comprado para o congelador. Sem
     * [dueDate], o servidor usa a do tipo de armazenamento do sítio, se tiver. Com [barcodeId], [text] é
     * quantas embalagens desse código, e o lote fica com ele, no produto dele (docs/fluxos.md, percurso 3).
     */
    fun purchaseOther(text: String, unitId: String, dueDate: LocalDate?, locationId: String?, barcodeId: String? = null): Boolean {
        val (house, product) = current() ?: return true
        val barcode = barcodeId?.let { house.barcodes[it] }
        val input = if (barcode != null) {
            val owner = house.products[barcode.productId] ?: product
            val qty = packsQty(barcode, text) ?: return false
            val base = house.units.values.firstOrNull { it.isBase && it.dimension == owner.dimension } ?: return false
            PurchaseInput(owner.id, qty = qty.toString(), unitId = base.id, barcodeId = barcode.id, dueDate = dueDate?.toString(), locationId = locationId)
        } else {
            val value = parse(text)?.takeIf { it > Quantity.ZERO } ?: return false
            house.converter(product).toBase(value, unitId)?.takeIf { it > Quantity.ZERO } ?: return false
            PurchaseInput(product.id, qty = value.toString(), unitId = unitId, dueDate = dueDate?.toString(), locationId = locationId)
        }
        actions.run { purchase(input) }
        return true
    }

    /** O total de [text] embalagens de [barcodeId], para o painel o mostrar por baixo ("6 L"); null se não for um número inteiro. */
    fun packsTotal(barcodeId: String, text: String): Amount? {
        val house = store.house.value ?: return null
        val barcode = house.barcodes[barcodeId] ?: return null
        val owner = house.products[barcode.productId] ?: return null
        return packsQty(barcode, text)?.let { house.amount(owner, it) }
    }

    /** [text] embalagens de [barcode], na unidade base: só um número inteiro de embalagens, e mais de 0. */
    private fun packsQty(barcode: BarcodeDto, text: String): Quantity? {
        val pack = barcode.packQty?.let(Quantity::parse)?.takeIf { it > Quantity.ZERO } ?: return null
        val count = parse(text)?.takeIf { it > Quantity.ZERO && it.milli % Quantity.ONE.milli == 0L } ?: return null
        return Quantity(pack.milli * (count.milli / Quantity.ONE.milli))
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
            price = edit.price,
            pricePerQty = edit.pricePerQty,
        )
        actions.save(Res.string.lot_saved) { editLot(lotId, input) }
    }

    /**
     * Cria uma loja no Editar de um lote, onde se escolhe (docs/fluxos.md, Criar onde se escolhe), e
     * passa-lhe o id para ficar escolhida. Precisa de rede, como tudo o que muda o catálogo.
     */
    fun createStore(name: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            try {
                onCreated(catalog.createStore(name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                actions.send(StockEvent.Failed(catalogError(e)))
            }
        }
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
     * O sítio de uma compra, como no servidor (docs/stock.md, Comprar): o de [barcode], se ele disser como se
     * arruma (o da regra do produto, se for desse tipo, ou senão o sítio desse tipo); senão, o da regra.
     */
    private fun purchasePlace(house: House, product: ProductDto, barcode: BarcodeDto?): String? {
        val rule = house.tree.location(product.id, LotEvent.PURCHASE).value
        val storage = barcode?.storage ?: return rule
        return rule?.takeIf { house.storageOf(it) == storage } ?: house.placeOf(storage)?.id ?: rule
    }

    /**
     * O código lido, se for do separador aberto: o do produto ou, em "Todas", o de qualquer produto da família.
     * Noutro separador, não conta.
     */
    private fun scanned(house: House, product: ProductDto): BarcodeDto? =
        route.barcodeId?.let { house.barcodes[it] }?.takeIf { it.productId in house.tree.servedBy(product.id) }

    /**
     * A embalagem que "Comprar" compra sem perguntar (docs/fluxos.md, percurso 3): a do código lido, ou a única
     * do produto. Uma só embalagem de uma variedade, na ficha do pai, pergunta na mesma, porque o que se compra
     * pode ser da variedade desconhecida (a batata da horta), e isso é "Outra quantidade".
     */
    private fun directPack(house: House, product: ProductDto): BarcodeDto? =
        scanned(house, product) ?: house.packsToBuy(product).singleOrNull()?.takeIf { it.productId == product.id }

    /** Um grupo de lotes que se distingue na mão (House.consumeGroups), como aparece no painel que pergunta de onde. */
    private fun lotChoice(house: House, product: ProductDto, group: List<LotDto>, moves: Amount?, today: LocalDate): LotChoice {
        val first = group.first()
        val owner = house.products[first.productId] ?: product
        val barcode = first.barcodeId?.let { house.barcodes[it] }
        val total = group.fold(Quantity.ZERO) { sum, lot -> sum + (lot.quantity ?: Quantity.ZERO) }
        return LotChoice(
            lotId = first.id,
            name = barcode?.let { brandText(it) },
            brand = barcode?.let { it.brand ?: it.label },
            variety = owner.name.takeIf { owner.id != product.id },
            unknownVariety = owner.id == product.id && house.tree.varietiesOf(product.id).isNotEmpty(),
            barcodeId = barcode?.id,
            code = barcode?.code,
            pack = barcode?.packQty?.let { house.amount(product, first, Quantity.parse(it)) },
            packs = house.packs(product, group),
            amount = house.amount(product, first, total),
            moves = moves,
            opened = first.isOpen,
            storage = house.storageOf(first.locationId),
            location = first.locationId?.let { house.locations[it]?.name },
            dueDate = first.dueDate,
            tone = dueTone(first.dueDate, today, house.settings.dueSoonDays),
        )
    }

    /** Abre o separador de [productId], o pai ou uma variedade da família; não é navegar. */
    fun select(productId: String) {
        selected.value = productId
    }

    private fun current(): Pair<House, ProductDto>? {
        val house = store.house.value ?: return null
        return house to (house.products[selected.value] ?: return null)
    }

    private fun build(inputs: ProductInputs): ProductUi {
        val house = inputs.house ?: return ProductUi()
        val product = house.products[inputs.selected] ?: return ProductUi(loaded = true)
        val lots = house.lotsInUse(product.id)
        val today = today()
        val presence = product.byPresence
        val stocked = lots.isNotEmpty()
        val first = lots.firstOrNull()
        // O que o botão rápido mexe, na unidade em que o lote se mostra.
        fun quickOf(lot: LotDto?) = lot?.let { house.quickAmount(product, it)?.let { qty -> house.amount(product, it, qty) } }
        val quick = quickOf(first)
        val offline = !inputs.online
        val onList = house.shoppingListItems.values.firstOrNull { it.productId == product.id && it.appliedBatchId == null }
        // O que "Comprar" compra: com várias embalagens e nenhuma certa, o botão diz só "Comprar" e abre a escolha.
        val toBuy = house.packsToBuy(product)
        val direct = directPack(house, product)
        val buyAmount = if (direct == null && toBuy.isNotEmpty()) null else house.onePack(product, direct?.id)?.let { house.amount(product, it) }
        val buyBrand = direct?.let { it.brand ?: it.label }
        // De onde gastar e o que abrir: um grupo só faz-se logo, com a embalagem no botão; mais, pergunta-se.
        fun choices(groups: List<List<LotDto>>, moves: (LotDto) -> Amount?) =
            if (presence) emptyList() else groups.map { lotChoice(house, product, it, moves(it.first()), today) }
        val consumeChoices = choices(house.consumeGroups(product.id)) { quickOf(it) }
        val openChoices = choices(house.openGroups(product.id)) { lot -> house.packOf(product, lot)?.let { house.amount(product, lot, it) } }
        val consumeOne = consumeChoices.singleOrNull()
        val openOne = openChoices.singleOrNull()
        val buttons = buildList {
            if (presence) {
                add(ActionButton(ProductAction.Consume, null, !offline && stocked))
                add(ActionButton(ProductAction.Purchase, null, !offline, buyBrand))
            } else {
                add(ActionButton(ProductAction.Consume, consumeOne?.moves, !offline && consumeChoices.isNotEmpty(), consumeOne?.brand))
                add(ActionButton(ProductAction.Open, openOne?.moves, !offline && openChoices.isNotEmpty(), openOne?.brand))
                add(ActionButton(ProductAction.Purchase, buyAmount, !offline, buyBrand))
                add(ActionButton(ProductAction.Spoil, consumeOne?.moves, !offline && consumeChoices.isNotEmpty(), consumeOne?.brand))
                add(ActionButton(ProductAction.Move, null, !offline && stocked))
            }
            add(ActionButton(ProductAction.Adjust, null, !offline))
            add(ActionButton(ProductAction.PutOnList, null, onList == null))
        }
        val favorite = buttons.indexOfFirst { it.action == inputs.last && it.enabled }
        val ordered = if (favorite > 0) listOf(buttons[favorite]) + buttons.filterIndexed { i, _ -> i != favorite } else buttons
        val read = scanned(house, product)
        val barcode = read ?: house.preferredBarcode(product)
        val converter = house.converter(product)
        // A família do produto, o pai primeiro; vazia num produto sem pai nem variedades.
        val family = house.tree.familyOf(product.id).takeIf { it.size > 1 }.orEmpty()
        val total = house.total(product.id)
        fun sum(of: List<LotDto>) = of.fold(Quantity.ZERO) { sum, lot -> sum + (lot.quantity ?: Quantity.ZERO) }
        // Nas embalagens, o congelado entra nas linhas, e o aberto tem o cadeado nelas; fora delas, contam-se à parte.
        val packs = if (presence) null else house.packs(product, lots)
        val opened = if (packs == null) sum(lots.filter { it.isOpen }) else Quantity.ZERO
        val frozen = if (packs == null) sum(lots.filter { house.isFrozen(it) }) else Quantity.ZERO
        val notFrozen = total - frozen
        val lotLines = lots.map { lot ->
            val barcode = lot.barcodeId?.let { house.barcodes[it] }
            // O preço por embalagem, como na Lista; sem embalagem, pelo que o lote tem. Por presença, como foi pago.
            val basis = if (presence) null else barcode?.packQty?.let(Quantity::parse) ?: lot.quantity?.takeIf { it > Quantity.ZERO }
            LotLine(
                id = lot.id,
                productId = lot.productId,
                variety = lot.productId.takeIf { it != product.id }?.let { house.products[it]?.name },
                unknownVariety = lot.productId == product.id && product.parentId == null && family.isNotEmpty(),
                amount = lot.quantity?.let { house.amount(product, lot, it) },
                packs = if (presence) null else house.packs(product, listOf(lot)),
                opened = lot.isOpen,
                storage = house.storageOf(lot.locationId),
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
                code = barcode?.code,
                content = barcode?.packQty?.let { house.amount(product, lot, Quantity.parse(it)) },
                note = lot.note,
                imageId = barcode?.imageId ?: house.products[lot.productId]?.let { house.shownImageId(it) },
                price = lot.price?.let { pricePer(it, lot.pricePerQty, basis) },
                priceBasis = basis?.let { house.amount(product, lot, it) },
                storedPrice = lot.price,
                storedPricePerQty = lot.pricePerQty,
                qty = lot.quantity,
            )
        }
        // Os lotes em grupos do que se distingue na mão, e os grupos em secções por sítio (docs/fluxos.md, percurso 3).
        // Dentro de cada secção, os grupos vêm pela ordem de uso do primeiro lote; as secções, pela ordem dos sítios.
        val byId = lots.associateBy { it.id }
        fun shown(of: List<LotLine>): Amount? {
            val raw = of.map { byId.getValue(it.id) }
            return sum(raw).takeIf { !presence && it > Quantity.ZERO }?.let { house.amount(product, raw.first(), it) }
        }
        fun sections(of: List<LotLine>): List<LotSection> = of.groupBy { it.locationId }.entries
            .sortedWith(compareBy({ it.key == null }, { house.locations[it.key]?.sortOrder ?: 0 }, { house.locations[it.key]?.name?.lowercase() }))
            .map { (locationId, placed) ->
                val groups = placed.groupBy { it.productId to it.barcodeId }.values.map { grouped ->
                    val first = grouped.first()
                    LotGroup(
                        key = "$locationId:${first.productId}:${first.barcodeId}",
                        lots = grouped,
                        packs = if (presence) null else house.packs(product, grouped.map { byId.getValue(it.id) }),
                        amount = shown(grouped),
                    )
                }
                LotSection(locationId, locationId?.let { house.locations[it]?.name }, house.storageOf(locationId), shown(placed), groups)
            }
        // A família é uma ficha só (docs/fluxos.md, percurso 3): na lista do título, "Todas", que é o pai, e as variedades.
        val top = product.parentId?.let { house.products[it] } ?: product
        fun member(of: ProductDto) = FamilyMember(of.id, of.name, house.total(of.id).takeIf { !of.byPresence && it > Quantity.ZERO }?.let { house.amount(of, it) })
        val members = if (family.isEmpty()) emptyList() else listOf(member(top)) +
            house.tree.varietiesOf(top.id).mapNotNull { house.products[it] }.filter { !it.archived || it.id == product.id }
                .sortedBy { it.name.lowercase() }.map(::member)
        val familyTotal = house.total(top.id).takeIf { product.parentId != null && !presence && it > Quantity.ZERO }
        return ProductUi(
            loaded = true,
            id = product.id,
            name = product.name,
            familyName = top.name.takeIf { family.isNotEmpty() },
            members = members,
            familyTotal = familyTotal?.let { house.amount(top, it) },
            presence = presence,
            inStock = stocked,
            total = if (presence || notFrozen == Quantity.ZERO) null else house.amount(product, notFrozen),
            packs = packs,
            opened = if (presence || opened == Quantity.ZERO) null else house.amount(product, opened),
            frozen = if (presence || frozen == Quantity.ZERO) null else house.baseAmount(product, frozen),
            minimum = product.minStock?.let { house.amount(product, Quantity.parse(it)) },
            belowMinimum = !presence && product.minStock?.let { total < Quantity.parse(it) } == true,
            keepInStock = product.keepInStock,
            category = house.tree.categoryOf(product.id)?.let { house.categories[it]?.name },
            brand = barcode?.brand,
            pack = barcode?.packQty?.let { house.amount(product, Quantity.parse(it)) },
            code = barcode?.code,
            imageId = read?.imageId ?: house.shownImageId(product),
            actions = ordered,
            onList = onList?.let { house.shoppingLists[it.listId]?.name },
            packChoices = toBuy.map { barcode ->
                val owner = house.products[barcode.productId] ?: product
                PackChoice(
                    barcodeId = barcode.id,
                    name = brandText(barcode),
                    pack = barcode.packQty?.let { house.amount(owner, Quantity.parse(it)) },
                    imageId = barcode.imageId,
                    variety = owner.name.takeIf { owner.id != product.id },
                    code = barcode.code,
                    productId = owner.id,
                    packQty = barcode.packQty?.let(Quantity::parse),
                    locationId = purchasePlace(house, owner, barcode),
                    dueByStorage = dueByStorage(house, owner, today),
                )
            },
            buysPack = direct != null,
            consumeChoices = consumeChoices,
            openChoices = openChoices,
            lots = lotLines,
            lotSections = sections(lotLines),
            scannedPack = read?.id,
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
                    val packQty = barcode.packQty?.let(Quantity::parse)
                    BrandChoice(barcode.id, brandText(barcode), packQty?.let { qty -> owner?.let { house.amount(it, qty) } }, barcode.code, packQty)
                }
            },
            units = house.units.values.filter { converter.isConvertible(it.id) }.sortedWith(compareBy({ it.sortOrder }, { it.name })),
            displayUnit = house.units[product.displayUnitId],
            baseUnit = house.units.values.firstOrNull { it.isBase && it.dimension == product.dimension },
            totalInDisplay = converter.fromBase(total, product.displayUnitId),
            adjustPacks = if (presence) emptyList() else toBuy.mapNotNull { barcode ->
                val owner = house.products[barcode.productId] ?: product
                val pack = barcode.packQty?.let(Quantity::parse)?.takeIf { it > Quantity.ZERO } ?: return@mapNotNull null
                val qty = sum(lots.filter { it.barcodeId == barcode.id })
                AdjustPack(
                    barcode.id,
                    brandText(barcode),
                    house.amount(owner, pack),
                    Quantity(qty.milli * Quantity.ONE.milli / pack.milli),
                    owner.name.takeIf { owner.id != product.id },
                )
            },
            looseInDisplay = if (presence) null else converter.fromBase(sum(lots.filter { it.barcodeId == null }), product.displayUnitId),
            defaultLocationId = purchasePlace(house, product, null),
            dueByStorage = dueByStorage(house, product, today),
            online = inputs.online,
            busy = inputs.busy,
        )
    }
}

/** A validade que se propõe a [product] em cada tipo de armazenamento, já com a herança (docs/modelo-de-dados.md, Armazenamento). */
private fun dueByStorage(house: House, product: ProductDto, today: LocalDate): Map<String, LocalDate?> =
    Storage.all.associateWith { storage -> house.tree.dueDays(product.id, storage).value?.let { today.plus(DatePeriod(days = it)) } }

/** Como uma embalagem aparece num lote: a marca e a descrição ("Mimosa · 1 L"), ou o código, se não tiver nenhuma. */
private fun brandText(barcode: BarcodeDto): String = listOfNotNull(barcode.brand, barcode.label).joinToString(" · ").ifEmpty { barcode.code }

/** "1,5" ou "1.5"; null se não for um número com até 3 casas decimais. */
internal fun parse(text: String): Quantity? = runCatching { Quantity.parse(text.trim().replace(',', '.')) }.getOrNull()
