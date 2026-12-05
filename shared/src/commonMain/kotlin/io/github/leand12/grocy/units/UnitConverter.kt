package io.github.leand12.grocy.units

enum class Dimension { MASS, VOLUME, COUNT }

/** Uma linha de `unit`. As unidades de embalagem (pacote, lata) não têm dimensão nem fator. */
class UnitDef(val id: String, val dimension: Dimension?, val toBase: Factor?, val isBase: Boolean = false) {
    init {
        require((dimension == null) == (toBase == null)) { "dimensão e fator vêm juntos" }
    }
}

/** Uma linha de `product_unit`: `unitQty × unidade = baseQty × unidade base` ("1 pacote = 500 g"). */
class Conversion(val unitId: String, val unitQty: Quantity, val baseQty: Quantity)

/**
 * Converte quantidades de um produto entre as suas unidades e a unidade base da dimensão dele.
 * As regras estão em docs/modelo-de-dados.md (Unidades):
 * 1. unidade da mesma dimensão do produto: usa o fator (kg = 1000 g);
 * 2. senão, a conversão do produto para essa unidade (1 pacote = 500 g);
 * 3. senão, se a unidade tem dimensão, o fator até à base dessa dimensão e depois a conversão
 *    do produto para essa base (kg de ovos: kg → g, e 60 g = 1 ovo);
 * 4. senão, não é convertível.
 * Cada passo arredonda às milésimas, com a metade afastada do zero.
 */
class UnitConverter(private val dimension: Dimension, units: Collection<UnitDef>, conversions: Collection<Conversion>) {
    private val units = units.associateBy { it.id }
    private val conversions = conversions.associateBy { it.unitId }
    private val baseUnits = units.filter { it.isBase }.associateBy { it.dimension }

    fun isConvertible(unitId: String) = steps(unitId) != null

    /** Quantidade em [unitId] para a unidade base do produto; null se a unidade não for convertível. */
    fun toBase(quantity: Quantity, unitId: String): Quantity? =
        steps(unitId)?.fold(quantity) { q, step -> step.toBase(q) }

    /** Quantidade na unidade base do produto para [unitId]; null se a unidade não for convertível. */
    fun fromBase(quantity: Quantity, unitId: String): Quantity? =
        steps(unitId)?.reversed()?.fold(quantity) { q, step -> step.fromBase(q) }

    private fun steps(unitId: String): List<Step>? {
        val unit = units[unitId] ?: return null
        if (unit.dimension == dimension) return listOf(Step(unit.toBase!!.micro, MICRO))
        conversions[unitId]?.let { return listOf(it.step()) }
        val viaBase = unit.dimension?.let { baseUnits[it] }?.let { conversions[it.id] } ?: return null
        return listOf(Step(unit.toBase!!.micro, MICRO), viaBase.step())
    }

    private fun Conversion.step() = Step(baseQty.milli, unitQty.milli)

    /** Multiplica por numerator/denominator para ir para a base; divide para voltar. */
    private class Step(val numerator: Long, val denominator: Long) {
        fun toBase(q: Quantity) = Quantity(mulDivRound(q.milli, numerator, denominator))
        fun fromBase(q: Quantity) = Quantity(mulDivRound(q.milli, denominator, numerator))
    }

    private companion object {
        val MICRO = pow10(Factor.SCALE)
    }
}
