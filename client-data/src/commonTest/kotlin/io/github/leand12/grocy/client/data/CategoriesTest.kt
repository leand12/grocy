package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.CategoryDto
import io.github.leand12.grocy.catalog.ProductDto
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

    @Test
    fun `uma raiz conta as subcategorias de logo abaixo e os produtos ativos do ramo inteiro`() {
        fun product(id: String, category: String?, parent: String? = null, archived: Boolean = false) =
            ProductDto(id, id, null, category, parent, "mass", "quantity", "g", null, false, null, archived)
        val house = house.copy(
            products = listOf(
                product("leite-meio-gordo", "leite"),
                product("iogurte", "magros"),
                product("iogurte-natural", null, parent = "iogurte"),
                product("kefir", "iogurtes", archived = true),
                product("sal", null),
            ).associateBy { it.id },
        )
        // O iogurte natural é uma variedade: conta com o iogurte. O kefir está arquivado.
        assertEquals(mapOf("laticinios" to RootCount(2, 2), "fruta" to RootCount(0, 0)), house.rootCounts())
    }

    @Test
    fun `a árvore continua por baixo de uma subcategoria enquanto houver irmãs da de cima`() {
        val lines = house.categoryTree().withOpenBranches(setOf("laticinios", "leite", "iogurtes"))
        val tree = lines.map { it.id }.zip(lines.treeLines()).toMap()
        assertEquals(TreeLines(emptyList(), last = false, open = false), tree["fruta"])
        assertEquals(TreeLines(emptyList(), last = true, open = true), tree["laticinios"])
        assertEquals(TreeLines(emptyList(), last = false, open = false), tree["leite"])
        assertEquals(TreeLines(emptyList(), last = true, open = true), tree["iogurtes"])
        // Os iogurtes são a última das laticínios: o ramo delas já acabou, e não passa ao lado dos magros.
        assertEquals(TreeLines(listOf(false), last = true, open = false), tree["magros"])
    }

    @Test
    fun `o ramo de uma categoria passa ao lado das de dentro de uma irmã que não é a última`() {
        val house = House(
            categories = listOf(
                category("laticinios"),
                category("iogurtes", "laticinios"),
                category("magros", "iogurtes"),
                category("leite", "laticinios", order = 1),
            ).associateBy { it.id },
        )
        val lines = house.categoryTree().withOpenBranches(setOf("laticinios", "iogurtes"))
        assertEquals(listOf("laticinios", "iogurtes", "magros", "leite"), lines.map { it.id })
        assertEquals(TreeLines(listOf(true), last = true, open = false), lines.treeLines()[2])
    }
}
