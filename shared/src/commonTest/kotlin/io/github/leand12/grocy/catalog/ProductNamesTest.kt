package io.github.leand12.grocy.catalog

import kotlin.test.Test
import kotlin.test.assertEquals

class ProductNamesTest {
    @Test
    fun `numa frase, a variedade leva a família antes`() {
        assertEquals("Licor café", spokenName("Café", "Licor"))
        assertEquals("Feijão seco preto", spokenName("Preto", "Feijão seco"))
        assertEquals("Leite UHT", spokenName("UHT", "Leite"))
        assertEquals("Café", spokenName("Café", null))
    }

    @Test
    fun `ao entrar numa família, o nome perde o dela no início`() {
        assertEquals("Agulha", nameForFamily("Arroz agulha", null, "Arroz"))
        assertEquals("Meio-gordo", nameForFamily("leite meio-gordo", null, "Leite"))
        // Só uma palavra inteira, e nunca fica vazio
        assertEquals("Leiteira", nameForFamily("Leiteira", null, "Leite"))
        assertEquals("Leite", nameForFamily("Leite", null, "Leite"))
        assertEquals("Feijão preto seco", nameForFamily("Feijão preto seco", null, "Feijão seco"))
    }

    @Test
    fun `ao sair, ganha o nome da família, e entre famílias fica como está`() {
        assertEquals("Licor café", nameForFamily("Café", "Licor", null))
        assertEquals("Café", nameForFamily("Café", "Licor", "Vinagre"))
        assertEquals("", nameForFamily("", "Licor", null))
        // Sair e voltar a entrar dá o mesmo nome
        assertEquals("Café", nameForFamily(nameForFamily("Café", "Licor", null), null, "Licor"))
    }
}
