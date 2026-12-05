package io.github.leand12.grocy.units

import kotlin.math.abs

// Aritmética decimal em inteiros com escala fixa: 1.5 com escala 3 é 1500.
// O Kotlin multiplataforma não tem BigDecimal, e a vírgula flutuante não serve para quantidades.

private val decimalPattern = Regex("""^(-?)(\d+)(?:\.(\d+))?$""")

/** Lê "1.5" ou "1500" como inteiro na [scale] dada. Recusa mais casas decimais do que a escala. */
internal fun parseScaled(text: String, scale: Int, max: Long): Long {
    val (sign, whole, fraction) = decimalPattern.matchEntire(text.trim())?.destructured
        ?: throw NumberFormatException("Número inválido: '$text'")
    if (fraction.length > scale) throw NumberFormatException("Mais de $scale casas decimais: '$text'")
    val value = (whole.trimStart('0') + fraction.padEnd(scale, '0')).ifEmpty { "0" }.toLongOrNull()
        ?.takeIf { it <= max }
        ?: throw NumberFormatException("Número fora do intervalo: '$text'")
    return if (sign == "-") -value else value
}

/** Escreve sem zeros à direita: 1500 com escala 3 dá "1.5"; 1000000 dá "1000". */
internal fun formatScaled(value: Long, scale: Int): String {
    val divisor = pow10(scale)
    val fraction = (abs(value) % divisor).toString().padStart(scale, '0').trimEnd('0')
    val sign = if (value < 0) "-" else ""
    return sign + (abs(value) / divisor) + if (fraction.isEmpty()) "" else ".$fraction"
}

/** value × numerator ÷ denominator, arredondado ao inteiro mais próximo (metade afastada do zero). */
internal fun mulDivRound(value: Long, numerator: Long, denominator: Long): Long {
    require(denominator > 0) { "denominador tem de ser positivo" }
    val g = gcd(abs(numerator), denominator)
    val num = numerator / g
    val den = denominator / g
    if (num != 0L && abs(value) > Long.MAX_VALUE / abs(num)) throw ArithmeticException("Quantidade demasiado grande")
    val product = value * num
    val quotient = product / den
    val remainder = abs(product % den)
    return if (remainder * 2 >= den) quotient + (if (product < 0) -1 else 1) else quotient
}

internal fun pow10(exponent: Int): Long = (1..exponent).fold(1L) { acc, _ -> acc * 10 }

private tailrec fun gcd(a: Long, b: Long): Long = if (b == 0L) a else gcd(b, a % b)
