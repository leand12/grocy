package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.catalog.inheritConversions
import io.github.leand12.grocy.units.Conversion
import io.github.leand12.grocy.units.Dimension
import io.github.leand12.grocy.units.Factor
import io.github.leand12.grocy.units.Quantity
import io.github.leand12.grocy.units.UnitConverter
import io.github.leand12.grocy.units.UnitDef

/** Uma quantidade numa unidade, pronta a mostrar ("1,5 kg"). */
data class Amount(val value: Quantity, val unit: UnitDto)

/** Converte entre a unidade base de [product] e as outras, com as regras do modelo de dados (Unidades). */
fun House.converter(product: ProductDto): UnitConverter = converter(product.dimension, product.id)

/**
 * O mesmo, para um produto ainda por criar ([productId] null): só as unidades da mesma dimensão
 * convertem, e as do pai, se for uma variedade. Uma variedade usa as conversões do pai que não tem
 * (docs/catalogo.md, Conversões).
 */
fun House.converter(dimension: String, productId: String?, parentId: String? = productId?.let { products[it]?.parentId }): UnitConverter {
    val defs = units.values.map { UnitDef(it.id, it.dimension?.toDimension(), it.toBase?.let(Factor::parse), it.isBase) }
    return UnitConverter(dimension.toDimension(), defs, inheritConversions(conversionsOf(productId), conversionsOf(parentId)))
}

/** Só as conversões guardadas no próprio produto. */
private fun House.conversionsOf(productId: String?): List<Conversion> = productUnits.values
    .filter { productId != null && it.productId == productId }
    .map { Conversion(it.unitId, Quantity.parse(it.unitQty), Quantity.parse(it.baseQty)) }

/**
 * [baseQty] na unidade de visualização do produto. Abaixo de 1 numa unidade maior do que a base
 * (500 g num produto em kg), fica na base: "500 g" lê-se melhor do que "0,5 kg".
 */
fun House.amount(product: ProductDto, baseQty: Quantity): Amount? {
    val base = units.values.firstOrNull { it.isBase && it.dimension == product.dimension }
    val display = units[product.displayUnitId]
    val shown = display?.let { converter(product).fromBase(baseQty, it.id) }
    if (display != null && shown != null && (shown >= Quantity.ONE || display.dimension == null || display.id == base?.id)) {
        return Amount(shown, display)
    }
    return base?.let { Amount(baseQty, it) }
}

/** Uma quantidade escrita na unidade de visualização, na unidade base do produto; null se não converter. */
fun House.toBase(product: ProductDto, value: Quantity): Quantity? = converter(product).toBase(value, product.displayUnitId)

private fun String.toDimension() = when (this) {
    "mass" -> Dimension.MASS
    "volume" -> Dimension.VOLUME
    else -> Dimension.COUNT
}
