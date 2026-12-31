package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.money.Money
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.units.Quantity

/** O último preço de uma embalagem numa loja, por kg, litro ou unidade ([perUnit], se se souber), e a data da compra. */
data class LastPrice(val perPack: Money, val perUnit: Money?, val purchasedOn: String?)

/**
 * O último preço de um produto numa loja (docs/modelo-de-dados.md, Lotes): o do lote comprado mais
 * recente, que não veio de dividir outro (sem `sourceLotId`), de preferência da mesma marca. O telemóvel
 * tem os lotes, por isso calcula-o sem rede. Vem por embalagem de [packQty], se se souber; senão, como foi pago.
 */
fun House.lastPrice(productId: String, storeId: String?, barcodeId: String?, packQty: String?): LastPrice? {
    val lot = lots.values
        .filter { it.productId == productId && it.storeId == storeId && it.price != null && it.sourceLotId == null }
        .sortedWith(compareBy<LotDto> { it.barcodeId != barcodeId }.thenByDescending { it.purchasedOn.orEmpty() })
        .firstOrNull() ?: return null
    val price = lot.price ?: return null
    val perUnit = products[productId]?.let { unitPrice(price, lot.pricePerQty, it.dimension) }
    return LastPrice(pricePer(price, lot.pricePerQty, packQty?.let(Quantity::parse)), perUnit, lot.purchasedOn)
}

/** Um preço escrito, com vírgula ou ponto; null vazio ou mal escrito. */
fun parsePrice(text: String): Money? =
    text.trim().replace(',', '.').takeIf { it.isNotEmpty() }?.let { runCatching { Money.parse(it) }.getOrNull() }

/** 1 kg, 1 L ou 1 un, na unidade base: a quantidade de um preço por kg, litro ou unidade (docs/stock.md, Preços). */
fun unitPriceQty(dimension: String): Quantity = if (dimension == "count") Quantity.ONE else THOUSAND

private val THOUSAND = Quantity.parse("1000")

/** Um preço guardado por kg, litro ou unidade, como nas etiquetas; null sem a quantidade a que se refere (por presença). */
fun unitPrice(price: String, pricePerQty: String?, dimension: String): Money? =
    pricePerQty?.let { pricePer(price, it, unitPriceQty(dimension)) }

/**
 * A quantidade a que se refere um preço escrito (docs/stock.md, Preços): 1 kg, 1 L ou 1 un, se foi escrito
 * assim ([perUnit]), senão a [basis], a embalagem ou o lote. Sem base, o preço fica como foi pago.
 */
fun priceQty(perUnit: Boolean, basis: Quantity?, dimension: String): Quantity? = when {
    basis == null -> null
    perUnit -> unitPriceQty(dimension)
    else -> basis
}

/**
 * Um preço guardado ([price] por [pricePerQty], docs/stock.md, Preços) passado a [basis]: uma embalagem,
 * ou o que o lote tem agora. Sem as duas quantidades, fica como foi pago.
 */
fun pricePer(price: String, pricePerQty: String?, basis: Quantity?): Money {
    val money = Money.parse(price)
    val per = pricePerQty?.let(Quantity::parse)
    if (per == null || basis == null || per.milli == 0L) return money
    // Preço × base ÷ quantidade a que o preço se refere, arredondado ao cêntimo.
    return Money((money.cents * basis.milli + per.milli / 2) / per.milli)
}
