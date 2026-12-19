package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.money.Money
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.units.Quantity

/** O último preço de uma embalagem numa loja, e a data da compra. */
data class LastPrice(val perPack: Money, val purchasedOn: String?)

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
    val price = pricePer(lot.price ?: return null, lot.pricePerQty, packQty?.let(Quantity::parse))
    return LastPrice(price, lot.purchasedOn)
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
