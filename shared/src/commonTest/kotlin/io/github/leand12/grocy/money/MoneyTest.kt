package io.github.leand12.grocy.money

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MoneyTest {

    @Test
    fun `lê e escreve euros em texto decimal`() {
        assertEquals(199, Money.parse("1.99").cents)
        assertEquals(500, Money.parse("5").cents)
        assertEquals(50, Money.parse("0.5").cents)
        assertEquals("1.99", Money(199).toString())
        assertEquals("5", Money(500).toString())
        assertEquals("0.5", Money(50).toString())
        assertEquals("0", Money.ZERO.toString())
    }

    @Test
    fun `recusa texto que não cabe em numeric(10,2)`() {
        for (text in listOf("1.999", "1,99", "", "€1", "1e2", "100000000")) {
            assertFailsWith<NumberFormatException>(text) { Money.parse(text) }
        }
        assertEquals(Money.MAX_CENTS, Money.parse("99999999.99").cents)
    }
}
