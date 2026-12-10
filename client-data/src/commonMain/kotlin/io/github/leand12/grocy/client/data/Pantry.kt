package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.stock.LotDto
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

/** Quanto há de um produto por quantidade, na unidade base; num pai, da família. */
fun House.total(productId: String): Quantity = lotsInUse(productId).fold(Quantity.ZERO) { sum, lot -> sum + (lot.quantity ?: Quantity.ZERO) }

/**
 * Uma embalagem do lote, como o servidor a conta ao abrir e ao consumir: o `packQty` do código dele;
 * sem código, 1 un num produto contado à unidade; senão o lote inteiro, que é um só recipiente.
 */
fun House.packOf(product: ProductDto, lot: LotDto): Quantity? {
    val qty = lot.quantity ?: return null
    val pack = lot.barcodeId?.let { barcodes[it]?.packQty }?.let(Quantity::parse)
        ?: Quantity.ONE.takeIf { product.dimension == "count" }
        ?: qty
    return minOf(pack, qty)
}

/**
 * O botão rápido de gastar (docs/fluxos.md, percurso 4): 1 unidade num produto contado à unidade (1
 * ovo, 1 iogurte), e 1 embalagem nos outros (o pacote de leite, o frasco). Nunca mais do que o lote tem.
 */
fun House.quickAmount(product: ProductDto, lot: LotDto): Quantity? {
    val qty = lot.quantity ?: return null
    return if (product.dimension == "count") minOf(Quantity.ONE, qty) else packOf(product, lot)
}

/**
 * O código preferido (docs/modelo-de-dados.md, Produtos e códigos de barras): o favorito ou, sem
 * favorito, o mais comprado; num empate, o mais antigo. Um pai sem códigos seus usa o mais comprado da família.
 */
fun House.preferredBarcode(product: ProductDto): BarcodeDto? = preferredBarcode(product, purchases(), barcodes.values.groupBy { it.productId })

/**
 * A imagem que se mostra de um produto (docs/modelo-de-dados.md, Produtos): a dele, se tiver (a fruta);
 * senão, a da embalagem do código preferido.
 */
fun House.shownImageId(product: ProductDto): String? = product.imageId ?: preferredBarcode(product)?.imageId

/** [shownImageId] de todos os produtos que têm imagem, de uma vez, para as listas. */
fun House.shownImages(): Map<String, String> {
    val bought = purchases()
    val byProduct = barcodes.values.groupBy { it.productId }
    return products.values.mapNotNull { product ->
        val imageId = product.imageId ?: preferredBarcode(product, bought, byProduct)?.imageId
        imageId?.let { product.id to it }
    }.toMap()
}

/** Quantas vezes se comprou cada código: os lotes que entraram, e não os que vieram de outro. */
private fun House.purchases(): Map<String?, Int> = lots.values.filter { it.sourceLotId == null }.groupingBy { it.barcodeId }.eachCount()

private fun House.preferredBarcode(product: ProductDto, bought: Map<String?, Int>, byProduct: Map<String, List<BarcodeDto>>): BarcodeDto? {
    product.favoriteBarcodeId?.let { id -> barcodes[id]?.let { return it } }
    // Os ids são UUIDv7, que crescem com o tempo: o mais pequeno é o mais antigo.
    fun mostBought(codes: List<BarcodeDto>) = codes.minWithOrNull(compareBy<BarcodeDto> { -(bought[it.id] ?: 0) }.thenBy { it.id })
    return mostBought(byProduct[product.id].orEmpty())
        ?: product.takeIf { it.parentId == null }?.let { mostBought(tree.varietiesOf(it.id).flatMap { variety -> byProduct[variety].orEmpty() }) }
}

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
