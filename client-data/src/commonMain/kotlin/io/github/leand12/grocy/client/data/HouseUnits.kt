package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.catalog.inheritConversions
import io.github.leand12.grocy.stock.LotDto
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
 * (500 g num produto em kg), fica na base: "500 g" lê-se melhor do que "0,5 kg". Na unidade base, a
 * unidade escolhe-se pela quantidade ([automatic]).
 */
fun House.amount(product: ProductDto, baseQty: Quantity): Amount? {
    val base = units.values.firstOrNull { it.isBase && it.dimension == product.dimension }
    val display = units[product.displayUnitId]
    if (display == null || display.id == base?.id) return base?.let { automatic(it, baseQty) }
    val shown = converter(product).fromBase(baseQty, display.id)
    if (shown != null && (shown >= Quantity.ONE || display.dimension == null)) {
        return Amount(shown, display)
    }
    return base?.let { Amount(baseQty, it) }
}

/**
 * [baseQty] na unidade base, com a unidade automática (g ou kg, ml ou L). É como se mostra um lote congelado
 * (docs/fluxos.md, Regras comuns): o que se congela vai quase sempre ao peso, mesmo num produto contado à
 * unidade, e "400 g" diz mais do que "2,667 un".
 */
fun House.baseAmount(product: ProductDto, baseQty: Quantity): Amount? =
    units.values.firstOrNull { it.isBase && it.dimension == product.dimension }?.let { automatic(it, baseQty) }

/** Um lote na unidade em que se mostra: a de visualização ou, num congelador, a base ([baseAmount]). */
fun House.amount(product: ProductDto, lot: LotDto, qty: Quantity): Amount? = if (isFrozen(lot)) baseAmount(product, qty) else amount(product, qty)

/**
 * A unidade automática (docs/fluxos.md, Regras comuns): 850 g, mas 10,8 kg; 330 ml, mas 1,5 L. Na unidade
 * maior ficam duas casas decimais, e uma a partir de 10: "10,801 kg" diz mais do que se precisa de ler.
 */
private fun House.automatic(base: UnitDto, baseQty: Quantity): Amount {
    val bigger = BIGGER[base.code]?.let { code -> units.values.firstOrNull { it.code == code } }
    val factor = bigger?.toBase?.let(Quantity::parse)
    if (bigger == null || factor == null || baseQty < factor) return Amount(baseQty, base)
    val value = baseQty.scale(Quantity.ONE, factor)
    return Amount(value.rounded(if (value >= TEN) 1 else 2), bigger)
}

/** A unidade para onde passa a base quando chega a 1 dela. */
private val BIGGER = mapOf("g" to "kg", "ml" to "l")

private val TEN = Quantity.parse("10")

/** Arredondada a [decimals] casas, com a metade para cima (as quantidades que se mostram nunca são negativas). */
private fun Quantity.rounded(decimals: Int): Quantity {
    var step = 1L
    repeat(Quantity.SCALE - decimals) { step *= 10 }
    return Quantity((milli + step / 2) / step * step)
}

/**
 * Quanto há em embalagens (docs/fluxos.md, Em embalagens): uma linha por tamanho, as maiores primeiro, e
 * no fim a dos lotes sem código.
 */
data class Packs(val lines: List<PackLine>) {
    /**
     * Uma linha só, que diz uma quantidade só ("2,4 kg", "🔓 210 ml"): é o total, e o total à parte
     * repeti-la-ia.
     */
    val isTotal: Boolean get() = lines.singleOrNull()?.let { line ->
        when (line.count) {
            0 -> true
            null -> line.size == null || line.opened == null
            else -> false
        }
    } ?: false
}

/**
 * Uma linha de [Packs]. Num tamanho, [count] embalagens fechadas de [size] e, em [opened], o que há aberto
 * desse tamanho: "2 × 1 kg 🔓 320 g". Na dos lotes sem código, [count] é null, [size] é o que há
 * fechado e [opened] o que há aberto: "1,2 kg 🔓 300 g".
 */
data class PackLine(val count: Int?, val size: Amount?, val opened: Amount?)

/**
 * [lots] contados em embalagens, só na unidade automática (a base) e fora das contagens à unidade (8
 * iogurtes leem-se melhor do que "2 × 4 un"). O tamanho é o conteúdo do código do lote, e mais nada: a
 * marca, o sítio e a variedade não contam. Um lote fechado tem embalagens inteiras, porque o servidor abre o
 * resto (docs/stock.md, Lotes abertos); se não as tiver, o resto conta com o aberto, para o total bater certo. Null fora
 * da unidade automática, ou sem lotes por quantidade.
 */
fun House.packs(product: ProductDto, lots: List<LotDto>): Packs? {
    val automatic = units[product.displayUnitId]?.let { it.isBase && it.dimension == product.dimension } ?: true
    if (!automatic || product.dimension == "count") return null
    val closed = mutableMapOf<Quantity, Int>()
    val opened = mutableMapOf<Quantity, Quantity>()
    var loose = Quantity.ZERO
    var looseOpen = Quantity.ZERO
    var counted = false
    for (lot in lots) {
        val qty = lot.quantity ?: continue
        counted = true
        val pack = lot.barcodeId?.let { barcodes[it] }?.packQty?.let(Quantity::parse)?.takeIf { it > Quantity.ZERO }
        when {
            pack == null -> if (lot.isOpen) looseOpen += qty else loose += qty
            lot.isOpen -> opened[pack] = (opened[pack] ?: Quantity.ZERO) + qty
            else -> {
                closed[pack] = (closed[pack] ?: 0) + (qty.milli / pack.milli).toInt()
                val rest = qty % pack
                if (rest > Quantity.ZERO) opened[pack] = (opened[pack] ?: Quantity.ZERO) + rest
            }
        }
    }
    if (!counted) return null
    fun shown(qty: Quantity) = qty.takeIf { it > Quantity.ZERO }?.let { amount(product, it) }
    val sizes = (closed.keys + opened.keys).sortedDescending().mapNotNull { pack ->
        amount(product, pack)?.let { PackLine(closed[pack] ?: 0, it, opened[pack]?.let(::shown)) }
    }
    val rest = if (loose > Quantity.ZERO || looseOpen > Quantity.ZERO) PackLine(null, shown(loose), shown(looseOpen)) else null
    return Packs(sizes + listOfNotNull(rest))
}

/** Uma quantidade escrita na unidade de visualização, na unidade base do produto; null se não converter. */
fun House.toBase(product: ProductDto, value: Quantity): Quantity? = converter(product).toBase(value, product.displayUnitId)

private fun String.toDimension() = when (this) {
    "mass" -> Dimension.MASS
    "volume" -> Dimension.VOLUME
    else -> Dimension.COUNT
}
