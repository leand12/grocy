package io.github.leand12.grocy.units

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UnitConverterTest {
    // As unidades do sistema (V2__unidades_do_sistema.sql) que estes testes usam, mais um pacote.
    private val units = listOf(
        UnitDef("g", Dimension.MASS, Factor.parse("1"), isBase = true),
        UnitDef("kg", Dimension.MASS, Factor.parse("1000")),
        UnitDef("ml", Dimension.VOLUME, Factor.parse("1"), isBase = true),
        UnitDef("tbsp", Dimension.VOLUME, Factor.parse("15")),
        UnitDef("pc", Dimension.COUNT, Factor.parse("1"), isBase = true),
        UnitDef("dozen", Dimension.COUNT, Factor.parse("12")),
        UnitDef("pacote", null, null),
    )

    private fun q(text: String) = Quantity.parse(text)

    @Test
    fun `unidades da mesma dimensão usam o fator`() {
        val flour = UnitConverter(Dimension.MASS, units, emptyList())
        assertEquals(q("1500"), flour.toBase(q("1.5"), "kg"))
        assertEquals(q("0.25"), flour.fromBase(q("250"), "kg"))
        assertEquals(q("250"), flour.toBase(q("250"), "g"))
    }

    @Test
    fun `unidades de embalagem precisam de uma conversão do produto`() {
        val pasta = UnitConverter(Dimension.MASS, units, listOf(Conversion("pacote", q("1"), q("500"))))
        assertEquals(q("1000"), pasta.toBase(q("2"), "pacote"))
        assertEquals(q("0.6"), pasta.fromBase(q("300"), "pacote"))

        val flour = UnitConverter(Dimension.MASS, units, emptyList())
        assertFalse(flour.isConvertible("pacote"))
        assertNull(flour.toBase(q("1"), "pacote"))
    }

    @Test
    fun `outra dimensão passa pela base dessa dimensão`() {
        // Ovos contam-se à unidade; 60 g = 1 ovo permite usar g e também kg
        val eggs = UnitConverter(Dimension.COUNT, units, listOf(Conversion("g", q("60"), q("1"))))
        assertEquals(q("12"), eggs.toBase(q("1"), "dozen"))
        assertEquals(q("2"), eggs.toBase(q("120"), "g"))
        assertEquals(q("16.667"), eggs.toBase(q("1"), "kg"))
        assertEquals(q("0.18"), eggs.fromBase(q("3"), "kg"))
        assertFalse(eggs.isConvertible("ml"))
    }

    @Test
    fun `volume para massa com a densidade do produto`() {
        // Azeite em ml, com 1 c. sopa = 13,5 g declarado como 1 g = 1,111 ml
        val oil = UnitConverter(Dimension.VOLUME, units, listOf(Conversion("g", q("1"), q("1.111"))))
        assertEquals(q("30"), oil.toBase(q("2"), "tbsp"))
        assertEquals(q("111.1"), oil.toBase(q("0.1"), "kg"))
    }

    @Test
    fun `unidades desconhecidas não são convertíveis`() {
        val flour = UnitConverter(Dimension.MASS, units, emptyList())
        assertFalse(flour.isConvertible("inexistente"))
        assertTrue(flour.isConvertible("g"))
    }
}
