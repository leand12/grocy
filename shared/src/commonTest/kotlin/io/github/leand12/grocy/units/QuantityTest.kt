package io.github.leand12.grocy.units

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class QuantityTest {

    @Test
    fun `lê e escreve texto decimal sem zeros à direita`() {
        assertEquals(1500, Quantity.parse("1.5").milli)
        assertEquals(1_500_000, Quantity.parse("1500").milli)
        assertEquals(1, Quantity.parse("0.001").milli)
        assertEquals("1.5", Quantity.parse("1.500").toString())
        assertEquals("1500", Quantity(1_500_000).toString())
        assertEquals("0.001", Quantity(1).toString())
        assertEquals("0", Quantity.ZERO.toString())
        assertEquals("-2.25", Quantity(-2250).toString())
    }

    @Test
    fun `recusa texto que não cabe em numeric(14,3)`() {
        for (text in listOf("1.2345", "1,5", "", "abc", "1.", ".5", "1e3", "100000000000")) {
            assertFailsWith<NumberFormatException>(text) { Quantity.parse(text) }
        }
        assertEquals(Quantity.MAX_MILLI, Quantity.parse("99999999999.999").milli)
    }

    @Test
    fun `somar, subtrair e tirar embalagens inteiras`() {
        assertEquals(Quantity.parse("1750"), Quantity.parse("2000") - Quantity.parse("250"))
        assertEquals(Quantity.parse("2000.5"), Quantity.parse("2000") + Quantity.parse("0.5"))
        assertEquals(Quantity.parse("750"), Quantity.parse("1750") % Quantity.parse("1000"))
        assertEquals(Quantity.ZERO, Quantity.parse("2000") % Quantity.parse("1000"))
        assertEquals(Quantity.parse("0.5"), Quantity.parse("2.5") % Quantity.ONE)
    }

    @Test
    fun `escalar para outro número de porções`() {
        assertEquals(Quantity.parse("300"), Quantity.parse("200").scale(Quantity.parse("6"), Quantity.parse("4")))
        assertEquals(Quantity.parse("66.667"), Quantity.parse("200").scale(Quantity.parse("1"), Quantity.parse("3")))
        assertEquals(Quantity.parse("125"), Quantity.parse("250").scale(Quantity.parse("1.5"), Quantity.parse("3")))
    }

    @Test
    fun `fatores têm 6 casas decimais e são positivos`() {
        assertEquals("28.349523", Factor.parse("28.349523").toString())
        assertEquals("1000", Factor.parse("1000.000000").toString())
        assertFailsWith<NumberFormatException> { Factor.parse("1.0000001") }
        assertFailsWith<IllegalArgumentException> { Factor.parse("0") }
    }

    @Test
    fun `quantidade vezes fator dá a quantidade na unidade base`() {
        assertEquals(Quantity.parse("250"), Quantity.parse("1") * Factor.parse("250"))
        assertEquals(Quantity.parse("60"), Quantity.parse("0.06") * Factor.parse("1000"))
        assertEquals(Quantity.parse("28.35"), Quantity.parse("1") * Factor.parse("28.349523"))
        assertEquals(Quantity.ZERO, Quantity.parse("0.001") * Factor.parse("0.000001"))
    }

    @Test
    fun `multiplicar e dividir arredonda metade para longe do zero`() {
        assertEquals(17, mulDivRound(1000, 1, 60))   // 16,67 → 17
        assertEquals(1, mulDivRound(1, 1, 2))        // 0,5 → 1
        assertEquals(-1, mulDivRound(-1, 1, 2))      // -0,5 → -1
        assertEquals(0, mulDivRound(1, 1, 3))        // 0,33 → 0
        assertFailsWith<ArithmeticException> { mulDivRound(Long.MAX_VALUE / 2, 3, 1) }
    }
}
