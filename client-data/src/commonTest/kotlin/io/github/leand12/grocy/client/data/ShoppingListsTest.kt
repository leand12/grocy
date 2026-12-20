package io.github.leand12.grocy.client.data

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class ShoppingListsTest {
    @Test
    fun `as semanas de compras incluem o primeiro e o último dia mesmo ao mudar de ano`() {
        val today = LocalDate(2026, 12, 27)
        assertEquals(LocalDate(2027, 1, 2), today.shoppingThrough(1))
        assertEquals(LocalDate(2027, 1, 9), today.shoppingThrough(2))
    }
}
