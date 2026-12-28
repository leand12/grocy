package io.github.leand12.grocy.catalog

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StorageTest {
    @Test
    fun `um sítio mais quente não serve, mais frio serve e o Congelador é à parte`() {
        // O leite UHT fechado pode estar no Frigorífico
        assertFalse(Storage.unsuitable(Storage.FRIDGE, Storage.AMBIENT))
        assertFalse(Storage.unsuitable(Storage.FRIDGE, Storage.FRIDGE))
        assertFalse(Storage.unsuitable(Storage.AMBIENT, null))
        // Um refrigerado na Despensa, ou um congelado fora do Congelador
        assertTrue(Storage.unsuitable(Storage.AMBIENT, Storage.FRIDGE))
        assertTrue(Storage.unsuitable(Storage.FRIDGE, Storage.FREEZER))
        // Ir para o Congelador é congelar, que se confirma à parte
        assertTrue(Storage.unsuitable(Storage.FREEZER, Storage.FRIDGE))
        assertTrue(Storage.unsuitable(Storage.FREEZER, Storage.AMBIENT))
    }
}
