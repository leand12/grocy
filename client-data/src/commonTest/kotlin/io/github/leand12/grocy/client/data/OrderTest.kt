package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.CategoryDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OrderTest {

    private val meals = listOf("pequeno-almoco", "almoco", "jantar")

    @Test
    fun `subir e descer trocam com a vizinha, e na ponta não mexem`() {
        assertEquals(listOf("almoco", "pequeno-almoco", "jantar"), meals.movedBy("almoco", up = true))
        assertEquals(listOf("pequeno-almoco", "jantar", "almoco"), meals.movedBy("almoco", up = false))
        assertNull(meals.movedBy("pequeno-almoco", up = true))
        assertNull(meals.movedBy("jantar", up = false))
        assertNull(meals.movedBy("lanche", up = true))
    }

    @Test
    fun `a ordem por guardar põe no fim o que chegou a meio`() {
        val draft = listOf("jantar", "pequeno-almoco", "almoco")
        assertEquals(listOf("jantar", "pequeno-almoco", "almoco", "lanche"), (meals + "lanche").inOrder(draft) { it })
        assertEquals(meals, meals.inOrder(null) { it })
    }

    @Test
    fun `mexer e voltar a pôr no sítio não deixa nada por guardar`() {
        val there = meals.movedBy("almoco", up = true)!!
        val back = there.movedBy("almoco", up = false)!!
        assertTrue(meals.reorderedBy(there) { it })
        assertFalse(meals.reorderedBy(back) { it })
        assertFalse(meals.reorderedBy(null) { it })
    }

    @Test
    fun `a árvore desenha-se com a ordem por guardar das irmãs, e as outras ficam como estão`() {
        fun category(id: String, parent: String? = null, order: Int = 0) = CategoryDto(id, id, order, parent, null, null, null)
        val house = House(
            categories = listOf(
                category("fruta", order = 0),
                category("laticinios", order = 1),
                category("leite", "laticinios", order = 0),
                category("queijos", "laticinios", order = 1),
            ).associateBy { it.id },
        )
        val tree = house.withCategoryOrder(mapOf(null to listOf("laticinios", "fruta"))).categoryTree()
        assertEquals(listOf("laticinios", "leite", "queijos", "fruta"), tree.map { it.id })
    }
}
