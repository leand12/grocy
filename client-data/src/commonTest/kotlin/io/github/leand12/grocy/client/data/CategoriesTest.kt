package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.CategoryDto
import kotlin.test.Test
import kotlin.test.assertEquals

class CategoriesTest {

    private fun category(id: String, parent: String? = null, order: Int = 0) = CategoryDto(id, id, order, parent, null, null, null)

    private val house = House(
        categories = listOf(
            category("laticinios", order = 1),
            category("leite", "laticinios"),
            category("iogurtes", "laticinios", order = 1),
            category("magros", "iogurtes"),
            category("fruta", order = 0),
        ).associateBy { it.id },
    )

    private fun visible(vararg open: String) = house.categoryTree().withOpenBranches(open.toSet()).map { it.id }

    @Test
    fun `fechada, uma categoria esconde as subcategorias todas`() {
        assertEquals(listOf("fruta", "laticinios"), visible())
        assertEquals(listOf("fruta", "laticinios"), visible("iogurtes"))
    }

    @Test
    fun `aberta, mostra as de dentro, e as de mais abaixo só com o ramo delas aberto`() {
        assertEquals(listOf("fruta", "laticinios", "leite", "iogurtes"), visible("laticinios"))
        assertEquals(listOf("fruta", "laticinios", "leite", "iogurtes", "magros"), visible("laticinios", "iogurtes"))
    }
}
