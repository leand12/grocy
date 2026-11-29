package io.github.leand12.grocy.units

import kotlin.jvm.JvmInline

/**
 * Quantas unidades base vale uma unidade (kg = 1000, onça = 28.349523), com 6 casas decimais:
 * o mesmo que `unit.to_base`, que é `numeric(18,6)`.
 */
@JvmInline
value class Factor(val micro: Long) {

    init {
        require(micro > 0) { "o fator tem de ser positivo" }
    }

    override fun toString() = formatScaled(micro, SCALE)

    companion object {
        const val SCALE = 6
        private const val MAX_MICRO = 999_999_999_999_999_999L

        fun parse(text: String) = Factor(parseScaled(text, SCALE, MAX_MICRO))
    }
}

/** Passa uma quantidade para a unidade base: 2 chávenas × 250 = 500 ml. Arredonda às milésimas. */
operator fun Quantity.times(factor: Factor) = Quantity(mulDivRound(milli, factor.micro, pow10(Factor.SCALE)))
