package io.github.leand12.grocy.units

import kotlin.jvm.JvmInline

/**
 * Quantidade com 3 casas decimais, guardada em milésimas: o mesmo que `numeric(14,3)` na base de dados.
 * No JSON vai como texto decimal ("1.5"), nunca como número de vírgula flutuante.
 *
 * `value class`: em tempo de execução é só um Long, mas o compilador não o deixa misturar com outros Long.
 */
@JvmInline
value class Quantity(val milli: Long) : Comparable<Quantity> {

    override fun compareTo(other: Quantity) = milli.compareTo(other.milli)

    // Dentro de numeric(14,3) somar ou subtrair duas quantidades nunca transborda o Long.
    operator fun plus(other: Quantity) = Quantity(milli + other.milli)

    operator fun minus(other: Quantity) = Quantity(milli - other.milli)

    /** O que sobra depois de tirar embalagens inteiras: 1750 % 1000 = 750. */
    operator fun rem(other: Quantity) = Quantity(milli % other.milli)

    /**
     * Multiplica por [numerator] ÷ [denominator], arredondando às milésimas: 200 g de uma receita para
     * 4 porções, feita para 6, dá `200.scale(6, 4)` = 300 g.
     */
    fun scale(numerator: Quantity, denominator: Quantity) = Quantity(mulDivRound(milli, numerator.milli, denominator.milli))

    override fun toString() = formatScaled(milli, SCALE)

    companion object {
        const val SCALE = 3

        /** O maior valor de `numeric(14,3)`: 99 999 999 999,999. */
        const val MAX_MILLI = 99_999_999_999_999L

        val ZERO = Quantity(0)
        val ONE = Quantity(1000)

        /** Lê "1.5", "1500" ou "0.001"; lança NumberFormatException com mais de 3 casas decimais ou fora do intervalo. */
        fun parse(text: String) = Quantity(parseScaled(text, SCALE, MAX_MILLI))
    }
}
