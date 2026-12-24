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
import io.github.leand12.grocy.client.data.OpeningPreview
import io.github.leand12.grocy.client.data.openingPreview
import io.github.leand12.grocy.client.data.CatalogEditor
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.Packs
import io.github.leand12.grocy.client.data.ShoppingLists
import io.github.leand12.grocy.client.data.Stock
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.byPresence
import io.github.leand12.grocy.client.data.consumeGroups
import io.github.leand12.grocy.client.data.converter
import io.github.leand12.grocy.client.data.cutsInUnits
import io.github.leand12.grocy.client.data.isFrozen
import io.github.leand12.grocy.client.data.isOpen
import io.github.leand12.grocy.client.data.lotsInUse
import io.github.leand12.grocy.client.data.onePack
import io.github.leand12.grocy.client.data.openInput
import io.github.leand12.grocy.client.data.opens
import io.github.leand12.grocy.client.data.openGroups
import io.github.leand12.grocy.client.data.openingUnit
import io.github.leand12.grocy.client.data.packOf
import io.github.leand12.grocy.client.data.packs
import io.github.leand12.grocy.client.data.packsToBuy
import io.github.leand12.grocy.client.data.placeOf
import io.github.leand12.grocy.client.data.pricePer
import io.github.leand12.grocy.client.data.preferredBarcode
import io.github.leand12.grocy.client.data.quantity
import io.github.leand12.grocy.client.data.quickAmount
import io.github.leand12.grocy.client.data.Recheck
import io.github.leand12.grocy.client.data.recheck
import io.github.leand12.grocy.client.data.recheckInput
import io.github.leand12.grocy.client.data.shownImageId
import io.github.leand12.grocy.client.data.storageOf
import io.github.leand12.grocy.client.data.total
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.lot_saved
import io.github.leand12.grocy.client.resources.stock_failed
import io.github.leand12.grocy.client.resources.stock_rechecked
import io.github.leand12.grocy.client.ui.DueTone
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.stock.AdjustInput
import io.github.leand12.grocy.stock.AdjustPart
import io.github.leand12.grocy.stock.ConsumeInput
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.LotPreservation
import io.github.leand12.grocy.stock.canUseAutomatically
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.client.data.LabelDate
import io.github.leand12.grocy.client.data.baseAmount
import kotlin.time.Clock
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

/**
 * A ficha de um produto; [barcodeId] é o código lido, quando se chegou cá a ler a embalagem, e [lotId] o lote que abre
 * logo o painel, como o "Ver lote" do "Hoje".
 */
@Serializable
data class ProductRoute(val id: String, val barcodeId: String? = null, val lotId: String? = null)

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
    val preservation: LotPreservation? = null,
    val canUse: Boolean = true,
    /** O que "Ainda está bom" faz neste lote; null se ele não estiver por verificar, ou se a resposta for outra. */
    val recheck: Recheck? = null,
    val openingAmount: Amount? = null,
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
    /** Abrir pergunta quanto, como em [LotChoice.asksAmount]. */
    val asksAmount: Boolean = false,
    /**
     * Um lote fechado com código acerta-se em embalagens inteiras deste conteúdo (na unidade base), e um fechado
     * contado à unidade em unidades inteiras ([wholeUnits]): o resto seria um aberto (docs/stock.md, Lotes abertos).
     */
    val adjustPack: Quantity? = null,
    val wholeUnits: Boolean = false,
    /** Abrir e gastar uma parte dizem-se em unidades inteiras que se cortam (House.cutsInUnits): a cebola em un. */
    val cutsInUnits: Boolean = false,
    /** O que "Abrir" abre, fixo (uma embalagem, 1 un); null num lote solto ao peso, em que se diz quanto (House.opens). */
    val opens: Amount? = null,
    val openingPreview: OpeningPreview,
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
data class BrandChoice(val id: String, val name: String, val pack: Amount?, val code: String, val packQty: Quantity? = null, val openingQty: Quantity? = null)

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
    val profileKey: String? = null,
    val requiredStorage: String? = null,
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
    /** Deitar fora tira uma embalagem ou, sem ela, o primeiro lote solto inteiro. */
    val spoil: Amount?,
    val opened: Boolean,
    val storage: String,
    val location: String?,
    val dueDate: String?,
    val tone: DueTone?,
    val preservation: LotPreservation? = null,
    /** Abrir pergunta quanto: um lote sem código, em massa ou volume, pode ser um frasco ou muitas courgettes. */
    val asksAmount: Boolean = false,
) {
    val label: PackLabel? get() = name?.let { PackLabel(it, barcodeId, code, pack) }
}

/** As ações de um toque no painel de um lote; mudar de sítio, acertar e editar abrem outro painel. */
/** O que o painel de um lote faz com ele. [Recheck] é o "Ainda está bom" de um lote por verificar. */
enum class LotAction { Consume, Open, Spoil, Recheck }

/**
 * Os campos de um lote que se corrigem (docs/stock.md, Editar um lote). O preço vai como a API o
 * guarda: [price] por [pricePerQty], ou como estava, se não se mexeu nele.
 */
data class LotEdit(
    val productId: String,
    val label: LabelDate?,
    val purchasedOn: LocalDate?,
    val storeId: String?,
    val barcodeId: String?,
    val note: String,
    val price: String? = null,
    val pricePerQty: String? = null,
    val openedAt: String? = null,
    val openedOn: String? = null,
    val confirmThawed: Boolean = false,
    val verifyConditions: Boolean = false,
    val skipReview: Boolean? = null,
    val updateInstructions: Boolean = false,
    val afterOpenHours: Int? = null,
    val afterThawHours: Int? = null,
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

/** Uma opção com nome: uma lista, uma loja, um produto. Num produto que é uma variedade, [family] é o nome do pai. */
data class Choice(val id: String, val name: String, val family: String? = null)

/** Um produto da família na lista do título da ficha: o pai ("Todas", com o total da família) ou uma variedade. */
data class FamilyMember(val id: String, val name: String, val total: Amount?)

/**
 * Uma linha do "Acertar" (docs/fluxos.md, percurso 3), como as linhas das embalagens da ficha: os lotes de um código
 * ([barcodeId]), os sem código ([loose]) ou, num produto sem códigos ou contado à unidade, todos. [closed] é o que há
 * fechado: em embalagens inteiras de [pack] com um código, em unidades inteiras num produto contado à unidade
 * ([whole]), e senão na unidade de visualização, como [opened]. Em "Todas", [variety] diz de que variedade é o código.
 */
data class AdjustRow(
    val barcodeId: String?,
    val loose: Boolean,
    val name: String?,
    val pack: Amount?,
    /** O conteúdo de uma embalagem, na unidade base. */
    val packQty: Quantity?,
    val variety: String?,
    val closed: Quantity,
    val opened: Quantity,
    val whole: Boolean,
)

/** O que se escreveu numa linha do "Acertar": null é o que ficou como estava. */
data class AdjustChange(val row: AdjustRow, val closed: Quantity?, val opened: Quantity?)

data class ProductUi(
    val loaded: Boolean = false,
    /** O produto do separador aberto. */
    val id: String = "",
    val name: String = "",
    /** A descrição do produto, em markdown, no fim da ficha. */
    val description: String? = null,
    /**
     * Numa família, o nome do pai, que vai no título, e a lista do título: "Todas" (o pai) e as variedades, cada uma
     * com o total (docs/fluxos.md, percurso 3). Numa variedade, [familyTotal] é o da família toda.
     */
    val familyName: String? = null,
    val members: List<FamilyMember> = emptyList(),
    val familyTotal: Amount? = null,
    val presence: Boolean = false,
    val inStock: Boolean = false,
    /** O total de tudo, na unidade de visualização, com o congelado: o frio vê-se nas secções por sítio, e não no cabeçalho. */
    val total: Amount? = null,
    /** Quanto há em embalagens, uma linha por tamanho, quando se conta assim (docs/fluxos.md, Em embalagens). */
    val packs: Packs? = null,
    /** O aberto conta-se à parte só sem [packs], que já o têm com o cadeado. */
    val opened: Amount? = null,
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
    val spoilChoices: List<LotChoice> = emptyList(),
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
    /** As linhas do "Acertar", cada uma com o que há agora fechado e aberto. */
    val adjustRows: List<AdjustRow> = emptyList(),
    /**
     * Para "Comprar outra quantidade": o sítio de uma compra (o do código lido, se ele disser como se arruma,
     * ou o da regra do produto) e a validade em cada tipo de armazenamento, já com a herança: escolher outro
     * sítio propõe a do tipo dele (docs/modelo-de-dados.md, Armazenamento).
     */
    val defaultLocationId: String? = null,
    val dueByStorage: Map<String, LocalDate?> = emptyMap(),
    val profileKey: String? = null,
    val requiredStorage: String? = null,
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
        ProductInputs(house, online, busy, last, id)
    }.combine(stockClock()) { inputs, _ -> build(inputs) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProductUi())

    /** As ações de um toque; mudar de sítio, acertar e pôr na lista abrem um painel. */
    fun act(action: ProductAction) {
        val (house, product) = current() ?: return
        val lots = house.lotsInUse(product.id)
        when (action) {
            // Por presença, acaba tudo. Por quantidade, com mais de um grupo de lotes, o ecrã pergunta de onde (actFrom).
            ProductAction.Consume, ProductAction.Spoil -> {
                if (!product.byPresence) {
                    val choices = if (action == ProductAction.Spoil) state.value.spoilChoices else state.value.consumeChoices
                    choices.singleOrNull()?.let { actFrom(action, it.lotId) }
                    return
                }
                if (lots.isEmpty() || (action == ProductAction.Consume && lots.any { !it.canUseAutomatically(today().toString(), Clock.System.now()) })) return
                actions.run { consume(ConsumeInput(product.id, spoiled = action == ProductAction.Spoil)) }
            }
            ProductAction.Open -> {
                state.value.openChoices.singleOrNull()?.let { actFrom(action, it.lotId) }
                return
            }
            // Com embalagens e sem uma certa, o ecrã abre a escolha (purchasePack); sem nenhuma, 1 unidade de visualização.
            ProductAction.Purchase -> {
                val pack = directPack(house, product)
                if (pack == null && house.packsToBuy(product).isNotEmpty()) return
                actions.run { purchase(PurchaseInput(pack?.productId ?: product.id, barcodeId = pack?.id, dateMode = "auto")) }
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
                // Gastar um lote solto pergunta quanto (consumeAmount); deitar fora tira uma embalagem, ou o lote solto inteiro.
                val spoiled = action == ProductAction.Spoil
                val qty = (if (spoiled) house.packOf(product, lot) else house.quickAmount(product, lot)) ?: return
                actions.run { consume(ConsumeInput(product.id, qty = qty.toString(), lotId = lot.id, spoiled = spoiled)) }
            }
            ProductAction.Open -> actions.run { open(OpenInput(product.id, lotId = lot.id)) }
            else -> return
        }
        last.value.value = action
    }

    /** Muda o que o botão rápido mexe (1 embalagem) para [locationId]; por presença, muda tudo. */
    fun moveTo(locationId: String, freezeConfirmed: Boolean) {
        val (house, product) = current() ?: return
        val input = if (product.byPresence) {
            TransferInput(product.id, locationId)
        } else {
            val lot = house.lotsInUse(product.id).firstOrNull { it.locationId != locationId } ?: return
            TransferInput(product.id, locationId, qty = house.packOf(product, lot)?.toString(), lotId = lot.id)
        }
        actions.run { transfer(input.copy(freezeConfirmed = freezeConfirmed)) }
        last.value.value = ProductAction.Move
    }

    /**
     * Acerta o que mudou nas linhas do "Acertar" (docs/fluxos.md, percurso 3), num batch só: o fechado em embalagens
     * ou na unidade de visualização, e o aberto na unidade de visualização. Devolve false se o fechado de um produto
     * contado à unidade não der unidades inteiras.
     */
    fun adjustRows(changes: List<AdjustChange>): Boolean {
        val (house, product) = current() ?: return true
        val converter = house.converter(product)
        fun base(value: Quantity) = converter.toBase(value, product.displayUnitId)
        val parts = changes.mapNotNull { change ->
            val row = change.row
            val closed = change.closed?.takeIf { it != row.closed }?.let { value ->
                row.packQty?.let { Quantity(it.milli * value.milli / Quantity.ONE.milli) } ?: base(value) ?: return false
            }
            if (closed != null && row.whole && closed % Quantity.ONE != Quantity.ZERO) return false
            val opened = change.opened?.takeIf { it != row.opened }?.let { base(it) ?: return false }
            if (closed == null && opened == null) return@mapNotNull null
            AdjustPart(row.barcodeId, row.loose, closed?.toString(), opened?.toString())
        }
        if (parts.isNotEmpty()) {
            actions.run { adjust(AdjustInput(product.id, parts = parts)) }
            last.value.value = ProductAction.Adjust
        }
        return true
    }

    /**
     * Abre um lote e gasta logo parte do que se abriu (docs/fluxos.md, percurso 3), na unidade em que o lote se mostra.
     * [opened] só conta num lote solto ao peso; nos outros, abre-se uma embalagem ou 1 un. [used] vazio é só abrir.
     * Devolve false se não for uma quantidade, ou se se gastar mais do que se abre.
     */
    fun openWith(lotId: String, opened: String, used: String, hours: Int?): Boolean {
        val (house, product) = current() ?: return true
        val lot = house.lots[lotId] ?: return true
        val openedValue = opened.ifBlank { null }?.let { parse(it) ?: return false }
        val usedValue = used.ifBlank { null }?.let { parse(it)?.takeIf { value -> value >= Quantity.ZERO } ?: return false }
        val input = house.openInput(product, lot, openedValue, usedValue, hours) ?: return false
        actions.run { open(input) }
        last.value.value = ProductAction.Open
        return true
    }

    /**
     * Gasta [text] de um lote sem código fechado (docs/fluxos.md, percurso 4), na unidade em que ele se mostra. Na
     * cebola em unidades, o servidor corta: 0,5 un deixam a outra metade aberta (docs/stock.md, Consumir).
     */
    fun consumeAmount(lotId: String, text: String): Boolean {
        val (house, product) = current() ?: return true
        val lot = house.lots[lotId] ?: return true
        val value = parse(text)?.takeIf { it > Quantity.ZERO } ?: return false
        val unitId = if (house.isFrozen(lot)) null else product.displayUnitId
        actions.run { consume(ConsumeInput(product.id, qty = value.toString(), unitId = unitId, lotId = lot.id)) }
        last.value.value = ProductAction.Consume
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
        val today = today().toString()
        val now = Clock.System.now()
        val total = house.lotsInUse(product.id).filter { spoiled || it.canUseAutomatically(today, now) }
            .fold(Quantity.ZERO) { sum, lot -> sum + (lot.quantity ?: Quantity.ZERO) }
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
        actions.run { purchase(PurchaseInput(barcode.productId, barcodeId = barcode.id, dateMode = "auto")) }
        last.value.value = ProductAction.Purchase
    }

    /**
     * Compra [text] em [unitId], com a validade e o sítio escolhidos: serve também para o que não tem
     * código, como os legumes da horta, e para o que já vem congelado, comprado para o congelador. Sem
     * [label], o servidor pode sugerir uma revisão. Com [barcodeId], [text] é
     * quantas embalagens desse código, e o lote fica com ele, no produto dele (docs/fluxos.md, percurso 3).
     */
    fun purchaseOther(text: String, unitId: String, label: LabelDate?, locationId: String?, barcodeId: String? = null): Boolean {
        val (house, product) = current() ?: return true
        val barcode = barcodeId?.let { house.barcodes[it] }
        val input = if (barcode != null) {
            val owner = house.products[barcode.productId] ?: product
            val qty = packsQty(barcode, text) ?: return false
            val base = house.units.values.firstOrNull { it.isBase && it.dimension == owner.dimension } ?: return false
            PurchaseInput(owner.id, qty = qty.toString(), unitId = base.id, barcodeId = barcode.id, locationId = locationId)
        } else {
            val value = parse(text)?.takeIf { it > Quantity.ZERO } ?: return false
            house.converter(product).toBase(value, unitId)?.takeIf { it > Quantity.ZERO } ?: return false
            PurchaseInput(product.id, qty = value.toString(), unitId = unitId, locationId = locationId)
        }
        actions.run {
            purchase(input.copy(dueDate = label?.date, dateMode = label?.mode ?: "auto", labelKind = label?.kind, labelPrecision = label?.precision))
        }
        return true
    }

    /** O total de [text] embalagens de [barcodeId], para o painel o mostrar por baixo ("6 L"); null se não for um número inteiro. */
    fun packsTotal(barcodeId: String, text: String): Amount? {
        val house = store.house.value ?: return null
        val barcode = house.barcodes[barcodeId] ?: return null
        val owner = house.products[barcode.productId] ?: return null
        return packsQty(barcode, text)?.let { purchaseAmount(house, owner, barcode, it) }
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
                // Um lote solto fechado pergunta quanto (consumeAmount): sem quantidade, o servidor tirava-o todo.
                val qty = if (product.byPresence) null else house.quickAmount(product, lot) ?: return
                actions.run { consume(ConsumeInput(product.id, qty = qty?.toString(), lotId = lot.id)) }
            }
            LotAction.Open -> actions.run { open(OpenInput(product.id, lotId = lot.id)) }
            LotAction.Spoil -> actions.run { consume(ConsumeInput(product.id, lotId = lot.id, spoiled = true)) }
            LotAction.Recheck -> {
                val input = house.recheckInput(lot, today()) ?: return
                actions.save(Res.string.stock_rechecked) { editLot(lot.id, input) }
            }
        }
    }

    /** Muda o lote inteiro para [locationId]. */
    fun moveLot(lotId: String, locationId: String, freezeConfirmed: Boolean) {
        val (_, product) = current() ?: return
        actions.run { transfer(TransferInput(product.id, locationId, lotId = lotId, freezeConfirmed = freezeConfirmed)) }
    }

    /**
     * Acerta o lote para [text]: um fechado com código em embalagens inteiras, um fechado contado à unidade em unidades
     * inteiras ([adjustPackOf]), e os outros na unidade em que se mostram (num congelado, a base). Devolve false se não
     * for uma quantidade que sirva.
     */
    fun adjustLot(lotId: String, text: String): Boolean {
        val (house, product) = current() ?: return true
        val lot = house.lots[lotId] ?: return true
        val value = parse(text)?.takeIf { it >= Quantity.ZERO } ?: return false
        val (pack, whole) = adjustPackOf(house, product, lot)
        if ((pack != null || whole) && value % Quantity.ONE != Quantity.ZERO) return false
        val input = if (pack != null) {
            AdjustInput(product.id, lotId = lot.id, qty = Quantity(pack.milli * value.milli / Quantity.ONE.milli).toString())
        } else {
            AdjustInput(product.id, lotId = lot.id, qty = value.toString(), unitId = if (house.isFrozen(lot)) null else product.displayUnitId)
        }
        actions.run { adjust(input) }
        return true
    }

    /**
     * Como se acerta um lote (docs/stock.md, Lotes abertos): um fechado com código, em embalagens inteiras do conteúdo
     * dele; um fechado contado à unidade, em unidades inteiras (true); os outros, como se quiser.
     */
    private fun adjustPackOf(house: House, product: ProductDto, lot: LotDto): Pair<Quantity?, Boolean> {
        if (lot.isOpen) return null to false
        if (product.dimension == "count") return null to true
        return house.openingUnit(product, lot) to false
    }

    /** Corrige o lote. A quantidade, o sítio e a abertura mudam só pelas operações. */
    fun editLot(lotId: String, edit: LotEdit) {
        val input = LotInput(
            dueDate = edit.label?.date,
            dateMode = edit.label?.mode,
            labelKind = edit.label?.kind,
            labelPrecision = edit.label?.precision,
            openedAt = edit.openedAt,
            openedOn = edit.openedOn,
            confirmThawed = edit.confirmThawed,
            verifyConditions = edit.verifyConditions,
            skipReview = edit.skipReview,
            updateInstructions = edit.updateInstructions,
            afterOpenHours = edit.afterOpenHours,
            afterThawHours = edit.afterThawHours,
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
        val rule = house.tree.location(product.id, LotEvent.PURCHASE, barcode?.profileKey).value
        val storage = purchaseStorage(house, product, barcode) ?: return rule
        return rule?.takeIf { house.storageOf(it) == storage } ?: house.placeOf(storage)?.id
    }

    private fun purchaseStorage(house: House, product: ProductDto, barcode: BarcodeDto?) =
        barcode?.storage ?: Profiles.get(house.tree.profileKey(product.id, barcode?.profileKey))?.defaultStorage

    private fun purchaseAmount(house: House, product: ProductDto, barcode: BarcodeDto?, qty: Quantity) =
        if (purchaseStorage(house, product, barcode) == Storage.FREEZER) house.baseAmount(product, qty) else house.amount(product, qty)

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
            spoil = house.packOf(product, first)?.let { house.amount(product, first, it) },
            opened = first.isOpen,
            storage = house.storageOf(first.locationId),
            location = first.locationId?.let { house.locations[it]?.name },
            dueDate = first.dueDate,
            tone = first.stockTone(today, house.settings.dueSoonDays),
            preservation = first.preservation,
            asksAmount = !first.isOpen && house.openingUnit(product, first) == null,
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
        val now = Clock.System.now()
        fun usable(lot: LotDto) = lot.canUseAutomatically(today.toString(), now)
        val presence = product.byPresence
        val stocked = lots.isNotEmpty()
        val first = lots.firstOrNull()
        // O que o botão rápido mexe, na unidade em que o lote se mostra.
        fun quickOf(lot: LotDto?) = lot?.let { house.quickAmount(product, it)?.let { qty -> house.amount(product, it, qty) } }
        val offline = !inputs.online
        val onList = house.shoppingListItems.values.firstOrNull { it.productId == product.id && it.appliedBatchId == null }
        // O que "Comprar" compra: com várias embalagens e nenhuma certa, o botão diz só "Comprar" e abre a escolha.
        val toBuy = house.packsToBuy(product)
        val direct = directPack(house, product)
        val buyAmount = if (direct == null && toBuy.isNotEmpty()) null else house.onePack(product, direct?.id)?.let { purchaseAmount(house, product, direct, it) }
        val buyBrand = direct?.let { it.brand ?: it.label }
        // De onde gastar e o que abrir: um grupo só faz-se logo, com a embalagem no botão; mais, pergunta-se.
        fun choices(groups: List<List<LotDto>>, moves: (LotDto) -> Amount?) =
            if (presence) emptyList() else groups.map { lotChoice(house, product, it, moves(it.first()), today) }
        val consumeChoices = choices(house.consumeGroups(product.id, ::usable)) { quickOf(it) }
        val spoilChoices = choices(house.consumeGroups(product.id)) { quickOf(it) }
        val spoilOne = spoilChoices.singleOrNull()
        // O que "Abrir" abre: uma embalagem ou 1 un; num lote solto ao peso, diz-se quanto, e o botão não diz.
        val openChoices = choices(house.openGroups(product.id, ::usable)) { lot ->
            house.opens(product, lot)?.let { house.amount(product, lot, it) }
        }
        val consumeOne = consumeChoices.singleOrNull()
        val openOne = openChoices.singleOrNull()
        val buttons = buildList {
            if (presence) {
                add(ActionButton(ProductAction.Consume, null, !offline && stocked && lots.all(::usable)))
                add(ActionButton(ProductAction.Purchase, null, !offline, buyBrand))
            } else {
                add(ActionButton(ProductAction.Consume, consumeOne?.moves, !offline && consumeChoices.isNotEmpty(), consumeOne?.brand))
                add(ActionButton(ProductAction.Open, openOne?.moves, !offline && openChoices.isNotEmpty(), openOne?.brand))
                add(ActionButton(ProductAction.Purchase, buyAmount, !offline, buyBrand))
                add(ActionButton(ProductAction.Spoil, spoilOne?.spoil, !offline && spoilChoices.isNotEmpty(), spoilOne?.brand))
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
        // Nas embalagens, o aberto tem o cadeado nelas; fora delas, conta-se à parte. O congelado soma-se no total.
        val packs = if (presence) null else house.packs(product, lots)
        val opened = if (packs == null) sum(lots.filter { it.isOpen }) else Quantity.ZERO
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
                tone = lot.stockTone(today, house.settings.dueSoonDays, now),
                preservation = lot.preservation,
                canUse = usable(lot),
                recheck = house.recheck(lot, today),
                openingAmount = house.openingUnit(product, lot)?.let { house.amount(product, lot, it) },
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
                asksAmount = !presence && house.openingUnit(product, lot) == null,
                adjustPack = if (presence) null else adjustPackOf(house, product, lot).first,
                wholeUnits = !presence && adjustPackOf(house, product, lot).second,
                cutsInUnits = !presence && house.cutsInUnits(product, lot),
                openingPreview = house.openingPreview(lot),
                opens = if (presence) null else house.opens(product, lot)?.let { house.amount(product, lot, it) },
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
            description = product.description?.takeIf { it.isNotBlank() },
            familyName = top.name.takeIf { family.isNotEmpty() },
            members = members,
            familyTotal = familyTotal?.let { house.amount(top, it) },
            presence = presence,
            inStock = stocked,
            total = if (presence || total == Quantity.ZERO) null else house.amount(product, total),
            packs = packs,
            opened = if (presence || opened == Quantity.ZERO) null else house.amount(product, opened),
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
                    pack = barcode.packQty?.let { purchaseAmount(house, owner, barcode, Quantity.parse(it)) },
                    imageId = barcode.imageId,
                    variety = owner.name.takeIf { owner.id != product.id },
                    code = barcode.code,
                    productId = owner.id,
                    packQty = barcode.packQty?.let(Quantity::parse),
                    locationId = purchasePlace(house, owner, barcode),
                    dueByStorage = dueByStorage(house, owner, today, barcode.profileKey),
                    profileKey = house.tree.profileKey(owner.id, barcode.profileKey),
                    requiredStorage = purchaseStorage(house, owner, barcode),
                )
            },
            buysPack = direct != null,
            consumeChoices = consumeChoices,
            spoilChoices = spoilChoices,
            openChoices = openChoices,
            lots = lotLines,
            lotSections = sections(lotLines),
            scannedPack = read?.id,
            moving = if (presence) null else first?.let { lot -> house.packOf(product, lot)?.let { house.amount(product, lot, it) } },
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
                    BrandChoice(barcode.id, brandText(barcode), packQty?.let { qty -> owner?.let { house.amount(it, qty) } }, barcode.code, packQty, barcode.openingQty?.let(Quantity::parse))
                }
            },
            units = house.units.values.filter { converter.isConvertible(it.id) }.sortedWith(compareBy({ it.sortOrder }, { it.name })),
            displayUnit = house.units[product.displayUnitId],
            baseUnit = house.units.values.firstOrNull { it.isBase && it.dimension == product.dimension },
            adjustRows = if (presence) emptyList() else adjustRows(house, product, lots, toBuy),
            defaultLocationId = purchasePlace(house, product, null),
            dueByStorage = dueByStorage(house, product, today),
            profileKey = house.tree.profileKey(product.id),
            requiredStorage = purchaseStorage(house, product, null),
            online = inputs.online,
            busy = inputs.busy,
        )
    }
}

/**
 * As linhas do "Acertar" (docs/fluxos.md, percurso 3). Num produto em massa ou volume com códigos, uma por código
 * ([codes], os da família num pai) e a dos lotes sem código; num produto contado à unidade, ou sem códigos, uma só,
 * com todos os lotes, porque aí abrir é abrir uma unidade, e o pack não conta.
 */
private fun adjustRows(house: House, product: ProductDto, lots: List<LotDto>, codes: List<BarcodeDto>): List<AdjustRow> {
    val converter = house.converter(product)
    fun sum(of: List<LotDto>) = of.fold(Quantity.ZERO) { sum, lot -> sum + (lot.quantity ?: Quantity.ZERO) }
    fun shown(of: List<LotDto>) = converter.fromBase(sum(of), product.displayUnitId) ?: Quantity.ZERO
    fun row(barcode: BarcodeDto?, loose: Boolean, of: List<LotDto>): AdjustRow {
        // partition: os que cumprem a condição e os outros, num par.
        val (opened, closed) = of.partition { it.isOpen }
        val owner = barcode?.let { house.products[it.productId] } ?: product
        val pack = (barcode?.openingQty ?: barcode?.packQty)?.let(Quantity::parse)?.takeIf { it > Quantity.ZERO }
        return AdjustRow(
            barcodeId = barcode?.id,
            loose = loose,
            name = barcode?.let { brandText(it) },
            pack = pack?.let { house.amount(owner, it) },
            packQty = pack,
            variety = owner.name.takeIf { owner.id != product.id },
            closed = pack?.let { Quantity(sum(closed).milli * Quantity.ONE.milli / it.milli) } ?: shown(closed),
            opened = shown(opened),
            whole = pack == null && product.dimension == "count",
        )
    }
    if (product.dimension == "count" || codes.isEmpty()) return listOf(row(null, loose = false, lots))
    return codes.map { code -> row(code, loose = false, lots.filter { it.barcodeId == code.id }) } + row(null, loose = true, lots.filter { it.barcodeId == null })
}

/** A validade que se propõe a [product] em cada tipo de armazenamento, já com a herança (docs/modelo-de-dados.md, Armazenamento). */
private fun dueByStorage(house: House, product: ProductDto, today: LocalDate, barcodeProfile: String? = null): Map<String, LocalDate?> =
    Storage.all.associateWith { storage ->
        if (storage == Storage.FREEZER && house.tree.profileKey(product.id, barcodeProfile) != null) null
        else house.tree.dueDays(product.id, storage, barcodeProfile).value?.let { today.plus(DatePeriod(days = it)) }
    }

/** Como uma embalagem aparece num lote: a marca e a descrição ("Mimosa · 1 L"), ou o código, se não tiver nenhuma. */
private fun brandText(barcode: BarcodeDto): String = listOfNotNull(barcode.brand, barcode.label).joinToString(" · ").ifEmpty { barcode.code }

/** "1,5" ou "1.5"; null se não for um número com até 3 casas decimais. */
internal fun parse(text: String): Quantity? = runCatching { Quantity.parse(text.trim().replace(',', '.')) }.getOrNull()
