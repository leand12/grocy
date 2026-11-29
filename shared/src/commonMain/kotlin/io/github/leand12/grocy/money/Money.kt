package io.github.leand12.grocy.money

import io.github.leand12.grocy.units.formatScaled
import io.github.leand12.grocy.units.parseScaled
import kotlin.jvm.JvmInline

/**
 * Valor em euros com 2 casas decimais, guardado em cêntimos: o mesmo que `numeric(10,2)` na base de dados.
 * No JSON vai como texto decimal ("1.99"), nunca como número de vírgula flutuante.
 */
@JvmInline
value class Money(val cents: Long) : Comparable<Money> {

    override fun compareTo(other: Money) = cents.compareTo(other.cents)

    override fun toString() = formatScaled(cents, SCALE)

    companion object {
        const val SCALE = 2

        /** O maior valor de `numeric(10,2)`: 99 999 999,99. */
        const val MAX_CENTS = 9_999_999_999L

        val ZERO = Money(0)

        /** Lê "1.99", "5" ou "0.5"; lança NumberFormatException com mais de 2 casas decimais ou fora do intervalo. */
        fun parse(text: String) = Money(parseScaled(text, SCALE, MAX_CENTS))
    }
}
