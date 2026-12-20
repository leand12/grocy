package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.OpenInput
import io.github.leand12.grocy.units.Quantity
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

// As contas do stock que o telemóvel faz sem rede, a partir dos lotes guardados. Seguem as regras do
// servidor (docs/stock.md), para o ecrã dizer o mesmo que a operação vai fazer.

/** Um lote com stock: "há" (por presença, sem quantidade) ou mais de 0. */
val LotDto.inStock: Boolean get() = quantity?.let { it > Quantity.ZERO } ?: true

val LotDto.isOpen: Boolean get() = openedOn != null

/** O tipo de armazenamento de um sítio (docs/modelo-de-dados.md, Armazenamento); sem sítio, ou sem tipo guardado, `ambient`. */
fun House.storageOf(locationId: String?): String = locationId?.let { locations[it]?.storage } ?: Storage.AMBIENT

/** Um lote congelado é um lote num congelador. */
fun House.isFrozen(lot: LotDto): Boolean = storageOf(lot.locationId) == Storage.FREEZER

/** O sítio de um tipo: o primeiro desse tipo, pela ordem das localizações, como no servidor. */
fun House.placeOf(storage: String): NamedItemDto? =
    locations.values.filter { storageOf(it.id) == storage }.minWithOrNull(compareBy({ it.sortOrder }, { it.name.lowercase() }))

/** A quantidade de um lote por quantidade; num lote por presença, null. */
val LotDto.quantity: Quantity? get() = qty?.let(Quantity::parse)

val ProductDto.byPresence: Boolean get() = stockMode == "presence"

/**
 * Os lotes com stock que servem a um produto, pela ordem de uso (docs/stock.md, Ordem de uso): os
 * abertos primeiro, depois a validade mais próxima e a compra mais antiga. Sem validade ou sem data,
 * no fim. Num pai, são os da família toda, como nas operações do servidor.
 */
fun House.lotsInUse(productId: String): List<LotDto> {
    val served = tree.servedBy(productId).toSet()
    return lots.values
        .filter { it.productId in served && it.inStock }
        .sortedWith(
            compareBy<LotDto> { !it.isOpen }
                .thenBy(nullsLast()) { it.dueDate }
                .thenBy(nullsLast()) { it.purchasedOn }
                .thenBy { it.id },
        )
}

/**
 * Por onde "Gastar" e "Deitar fora" podem começar (docs/fluxos.md, percurso 3): acaba-se primeiro o que está
 * aberto, por isso, se houver abertos, só eles; senão, todos. Um grupo só faz-se logo; mais do que um, pergunta-se.
 */
fun House.consumeGroups(productId: String): List<List<LotDto>> {
    val lots = lotsInUse(productId)
    return byHand(lots.filter { it.isOpen }.ifEmpty { lots })
}

/** O que "Abrir" pode abrir: os lotes fechados, agrupados como em [consumeGroups]. */
fun House.openGroups(productId: String): List<List<LotDto>> = byHand(lotsInUse(productId).filter { !it.isOpen })

/**
 * [lots] agrupados pelo que os distingue na mão: o produto (numa família), a embalagem e o sítio. Dois pacotes
 * iguais no mesmo sítio ficam juntos, e entre eles decide a ordem de uso. Os grupos e os lotes de cada um
 * seguem a ordem de [lots].
 */
private fun byHand(lots: List<LotDto>): List<List<LotDto>> = lots.groupBy { Triple(it.productId, it.barcodeId, it.locationId) }.values.toList()

/** Quanto há de um produto por quantidade, na unidade base; num pai, da família. */
fun House.total(productId: String): Quantity = lotsInUse(productId).fold(Quantity.ZERO) { sum, lot -> sum + (lot.quantity ?: Quantity.ZERO) }

/**
 * O que se abre de cada vez num lote, como no servidor (docs/stock.md, Lotes abertos): num produto contado à unidade,
 * 1 un, mesmo com o código de um pack; com código, o conteúdo dele. Null num lote sem código, em massa ou volume: pode
 * ser um frasco ou muitas courgettes, por isso abrir pergunta quanto.
 */
fun House.openingUnit(product: ProductDto, lot: LotDto): Quantity? =
    if (product.dimension == "count") {
        Quantity.ONE
    } else {
        lot.barcodeId?.let { barcodes[it]?.packQty }?.let(Quantity::parse)?.takeIf { it > Quantity.ZERO }
    }

/**
 * Uma embalagem do lote, como o servidor a conta ao abrir sem quantidade: a unidade de abertura ([openingUnit]);
 * num lote sem código, em massa ou volume, o lote inteiro. Nunca mais do que o lote tem.
 */
fun House.packOf(product: ProductDto, lot: LotDto): Quantity? {
    val qty = lot.quantity ?: return null
    return minOf(openingUnit(product, lot) ?: qty, qty)
}

/**
 * O botão rápido de gastar (docs/fluxos.md, percurso 4): 1 unidade num produto contado à unidade (1 ovo, 1 iogurte),
 * e 1 embalagem nos outros (o pacote de leite, o frasco). Num aberto, o que resta dele (a meia courgette). Null num
 * lote fechado sem código, em massa ou volume: pode ser um frasco ou muitas courgettes, por isso pergunta-se quanto.
 */
fun House.quickAmount(product: ProductDto, lot: LotDto): Quantity? =
    if (!lot.isOpen && openingUnit(product, lot) == null) null else packOf(product, lot)

/**
 * Um lote solto que se corta em unidades inteiras (docs/fluxos.md, percurso 3): sem código, de um produto em massa ou
 * volume que se mostra numa unidade (a cebola em un), fora do congelador. Abrir e gastar uma parte dele dizem-se em
 * unidades: o que se corta é uma unidade inteira. A conversão é uma média, por isso nada abre sozinho ao comprar.
 */
fun House.cutsInUnits(product: ProductDto, lot: LotDto): Boolean {
    if (lot.barcodeId != null || lot.isOpen || product.dimension == "count" || isFrozen(lot)) return false
    val display = units[product.displayUnitId] ?: return false
    // "un" é a base das contagens, por isso conta a dimensão: uma unidade de outra (ou só do produto), e não kg nem L.
    return display.dimension != product.dimension && display.dimension != "mass" && display.dimension != "volume"
}

/**
 * Abrir com "Quanto sobra?" num lote que se corta em unidades ([cutsInUnits]): abrem-se as unidades inteiras que cobrem
 * [left] (pelo menos uma), e o que falta delas gastou-se. Com [left] na unidade de visualização; null se não converter
 * ou se sobrar mais do que o lote tem.
 */
fun House.openCut(product: ProductDto, lot: LotDto, left: Quantity): OpenInput? {
    val units = maxOf(left.ceil(), Quantity.ONE)
    val open = cutBase(product, lot, units) ?: return null
    val kept = converter(product).toBase(left, product.displayUnitId)?.takeIf { it <= open } ?: return null
    return OpenInput(product.id, qty = open.toString(), lotId = lot.id, usedQty = (open - kept).toString())
}

/**
 * Gastar uma parte de uma unidade num lote que se corta em unidades: 0,333 un de cebola abrem uma e gastam um terço
 * dela, e o resto fica aberto. Null se [used] for de unidades inteiras (gasta-se sem abrir) ou se não chegar.
 */
fun House.consumeCut(product: ProductDto, lot: LotDto, used: Quantity): OpenInput? {
    if (used % Quantity.ONE == Quantity.ZERO) return null
    val open = cutBase(product, lot, used.ceil()) ?: return null
    val spent = converter(product).toBase(used, product.displayUnitId)?.takeIf { it <= open } ?: return null
    return OpenInput(product.id, qty = open.toString(), lotId = lot.id, usedQty = spent.toString())
}

/** [units] unidades de visualização, na unidade base, sem passar do lote. */
private fun House.cutBase(product: ProductDto, lot: LotDto, units: Quantity): Quantity? {
    val qty = lot.quantity ?: return null
    return converter(product).toBase(units, product.displayUnitId)?.let { minOf(it, qty) }
}

/** Arredondada para cima, para o número inteiro seguinte. */
private fun Quantity.ceil(): Quantity = Quantity((milli + Quantity.ONE.milli - 1) / Quantity.ONE.milli * Quantity.ONE.milli)

/**
 * O código preferido (docs/modelo-de-dados.md, Produtos e códigos de barras): o último comprado; sem
 * compras, o mais antigo. Um pai sem códigos seus usa os da família.
 */
fun House.preferredBarcode(product: ProductDto): BarcodeDto? = preferredBarcode(product, lastPurchases(), barcodes.values.groupBy { it.productId })

/**
 * As embalagens que "Comprar" oferece na ficha (docs/fluxos.md, percurso 3): os códigos do produto e, num
 * pai, os da família toda, da última comprada para as que nunca se compraram, como o código preferido.
 */
fun House.packsToBuy(product: ProductDto): List<BarcodeDto> {
    val served = tree.servedBy(product.id).toSet()
    return byLastPurchase(barcodes.values.filter { it.productId in served }, lastPurchases())
}

/**
 * A imagem que se mostra de um produto (docs/modelo-de-dados.md, Produtos): a dele, se tiver (a fruta);
 * senão, a da embalagem do código preferido.
 */
fun House.shownImageId(product: ProductDto): String? = product.imageId ?: preferredBarcode(product)?.imageId

/** [shownImageId] de todos os produtos que têm imagem, de uma vez, para as listas. */
fun House.shownImages(): Map<String, String> {
    val last = lastPurchases()
    val byProduct = barcodes.values.groupBy { it.productId }
    return products.values.mapNotNull { product ->
        val imageId = product.imageId ?: preferredBarcode(product, last, byProduct)?.imageId
        imageId?.let { product.id to it }
    }.toMap()
}

/**
 * A compra mais recente primeiro, como no servidor: pela data de compra (sem data, no fim) e depois pelo
 * id, que é UUIDv7 e cresce com o tempo.
 */
private val recentFirst = compareBy<LotDto, String?>(nullsLast(reverseOrder())) { it.purchasedOn }.thenByDescending { it.id }

/** A última compra de cada código: o lote mais recente que entrou, e não um que veio de dividir outro. */
private fun House.lastPurchases(): Map<String, LotDto> = buildMap {
    for (lot in lots.values) {
        val code = lot.barcodeId ?: continue
        if (lot.sourceLotId != null) continue
        val last = get(code)
        if (last == null || recentFirst.compare(lot, last) < 0) put(code, lot)
    }
}

/** [codes] do último comprado para os que nunca se compraram; entre estes, o mais antigo primeiro (os ids são UUIDv7). */
private fun byLastPurchase(codes: List<BarcodeDto>, last: Map<String, LotDto>): List<BarcodeDto> {
    val (bought, never) = codes.partition { it.id in last }
    return bought.sortedWith(compareBy<BarcodeDto, LotDto>(recentFirst) { last.getValue(it.id) }) + never.sortedBy { it.id }
}

private fun House.preferredBarcode(product: ProductDto, last: Map<String, LotDto>, byProduct: Map<String, List<BarcodeDto>>): BarcodeDto? =
    byLastPurchase(byProduct[product.id].orEmpty(), last).firstOrNull()
        ?: product.takeIf { it.parentId == null }?.let { byLastPurchase(tree.varietiesOf(it.id).flatMap { variety -> byProduct[variety].orEmpty() }, last).firstOrNull() }

/** O que comprar sem quantidade compra: a embalagem do código lido, a do preferido, ou 1 unidade de visualização. */
fun House.onePack(product: ProductDto, barcodeId: String? = null): Quantity? =
    barcodeId?.let { barcodes[it]?.packQty }?.let(Quantity::parse)
        ?: preferredBarcode(product)?.packQty?.let(Quantity::parse)
        ?: toBase(product, Quantity.ONE)

/** O que pede atenção no "Hoje" (docs/fluxos.md, percurso 4), calculado a partir dos lotes, por isso também sem rede. */
data class Attention(
    /** Lotes com a validade antes de hoje, os mais antigos primeiro. */
    val expired: List<LotDto>,
    /** Lotes que expiram de hoje até aos dias de aviso da casa. */
    val dueSoon: List<LotDto>,
    /** Produtos abaixo do stock mínimo, e os de "manter sempre em casa" sem nenhum lote. */
    val missing: List<ProductDto>,
) {
    val isEmpty: Boolean get() = expired.isEmpty() && dueSoon.isEmpty() && missing.isEmpty()
}

fun House.attention(today: LocalDate): Attention {
    val active = products.filterValues { !it.archived }
    val limit = today.plus(DatePeriod(days = settings.dueSoonDays))
    val dated = lots.values
        .filter { it.inStock && it.dueDate != null && it.productId in active }
        .sortedWith(compareBy<LotDto> { it.dueDate }.thenBy { active[it.productId]?.name?.lowercase() })
    val missing = active.values
        .filter { product ->
            when {
                product.byPresence -> product.keepInStock && lotsInUse(product.id).isEmpty()
                else -> product.minStock?.let { total(product.id) < Quantity.parse(it) } ?: false
            }
        }
        .sortedBy { it.name.lowercase() }
    return Attention(
        expired = dated.filter { LocalDate.parse(it.dueDate!!) < today },
        dueSoon = dated.filter { LocalDate.parse(it.dueDate!!) in today..limit },
        missing = missing,
    )
}
