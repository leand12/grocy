package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.recipes.IngredientAvailabilityDto
import io.github.leand12.grocy.recipes.RecipeAvailabilityDto
import io.github.leand12.grocy.recipes.RecipeSummaryDto
import io.github.leand12.grocy.shopping.ShoppingListItemDto
import io.github.leand12.grocy.units.Quantity
import kotlin.test.Test
import kotlin.test.assertEquals

class RecipesTest {

    private fun line(product: String, rule: String, needed: String?, inStock: String?, enough: Boolean) =
        IngredientAvailabilityDto("i-$product-$needed", product, rule, needed, inStock, enough, emptyList())

    private fun onList(product: String, list: String, applied: String? = null) = ShoppingListItemDto(
        id = "item-$product", listId = list, productId = product, freeText = null, qty = null, unitId = null, note = null, source = "manual",
        inCart = false, cartedAt = null, cartedBy = null, barcodeId = null, price = null, pricePerQty = null, appliedBatchId = applied,
        createdBy = null, createdAt = "2026-11-30T10:00:00Z", version = 1, fieldClock = emptyMap(),
    )

    @Test
    fun `pôr na lista o que falta leva quanto falta de cada produto, uma só vez`() {
        val availability = RecipeAvailabilityDto(
            "4",
            false,
            listOf(
                line("farinha", "consume", "250", "1000", true),
                line("leite", "consume", "500", "300", false),
                line("ovos", "consume", "2", "0", false),
                // A manteiga da massa e a da cobertura somam-se: 1200 g, e há 1000.
                line("manteiga", "consume", "600", "1000", false),
                line("manteiga", "consume", "600", "1000", false),
                line("tomilho", "check", "2", null, false),
                line("sal", "consume", null, null, false),
                line("açúcar", "consume", "100", "0", false),
            ),
        )
        val house = House(shoppingListItems = listOf(onList("açúcar", "sup"), onList("leite", "sup", applied = "b")).associateBy { it.id })

        val shortfall = house.shortfall(availability)
        assertEquals(
            listOf(
                MissingItem("leite", Quantity.parse("200")),
                MissingItem("ovos", Quantity.parse("2")),
                MissingItem("manteiga", Quantity.parse("200")),
                MissingItem("tomilho", null),
                MissingItem("sal", null),
            ),
            shortfall.add,
        )
        // O açúcar já está na lista; o leite aplicado ao stock já não conta.
        assertEquals(mapOf("açúcar" to listOf("sup")), shortfall.listed)
    }

    @Test
    fun `desconta todas as listas e o carrinho e acrescenta apenas o resto uma vez`() {
        val recipe = RecipeAvailabilityDto("2", false, listOf(
            line("farinha", "consume", "200", "100", false),
            line("farinha", "consume", "300", "100", false),
            line("sal", "check", null, null, false),
        ))
        val items = listOf(
            onList("farinha", "loja").copy(qty = "60", unitId = "g"),
            onList("farinha", "mercado").copy(id = "outro", qty = "40", unitId = "g", inCart = true, source = "auto"),
            onList("farinha", "loja", applied = "b").copy(id = "arrumado", qty = "200", unitId = "g"),
            onList("sal", "loja"),
        )
        val house = House(shoppingListItems = items.associateBy { it.id })
        val result = house.shortfall(recipe)
        assertEquals(listOf(MissingItem("farinha", Quantity.parse("300"))), result.add)
        assertEquals(mapOf("farinha" to listOf("loja", "mercado"), "sal" to listOf("loja")), result.listed)
        for (qty in listOf("300", "500")) {
            val extra = onList("farinha", "loja").copy(id = "novo", qty = qty, unitId = "g")
            assertEquals(emptyList(), house.copy(shoppingListItems = house.shoppingListItems + (extra.id to extra)).shortfall(recipe).add)
        }
    }

    @Test
    fun `sem quantidade conta uma embalagem e a variedade só cede o que sobra ao pai`() {
        val rice = ProductDto("arroz", "Arroz", null, null, null, "mass", "quantity", "g", null, false, null, false)
        val variety = rice.copy(id = "basmati", parentId = rice.id)
        val pack = BarcodeDto("b", variety.id, "560", null, null, "500", null)
        val item = onList(variety.id, "loja").copy(barcodeId = pack.id)
        val house = House(
            units = mapOf("g" to UnitDto("g", "g", "grama", null, "g", "mass", "1", true, true, 0)),
            products = listOf(rice, variety).associateBy { it.id },
            barcodes = mapOf(pack.id to pack),
            shoppingListItems = mapOf(item.id to item),
        )
        val recipe = RecipeAvailabilityDto("2", false, listOf(
            line(rice.id, "consume", "400", "0", false),
            line(variety.id, "consume", "300", "0", false),
        ))
        val result = house.shortfall(recipe)
        assertEquals(listOf(MissingItem(rice.id, Quantity.parse("200"))), result.add)
        // O basmati na lista conta para o arroz que a receita pede e para ele próprio.
        assertEquals(mapOf(rice.id to listOf("loja"), variety.id to listOf("loja")), result.listed)
        val withoutBarcode = house.copy(shoppingListItems = mapOf(item.id to item.copy(barcodeId = null)))
        assertEquals(result, withoutBarcode.shortfall(recipe))
    }

    private fun recipe(name: String, category: String? = null, minutes: Int? = null, missing: Int = 0) =
        RecipeSummaryDto("r-$name", name, "4", minutes, null, archived = false, missing = missing, categoryId = category)

    @Test
    fun `as receitas ficam em secções pela ordem das categorias, e as sem categoria no fim`() {
        val soups = NamedItemDto("sopas", "Sopas", 0)
        val desserts = NamedItemDto("sobremesas", "Sobremesas", 1)
        val unused = NamedItemDto("peixe", "Peixe", 2)
        val recipes = listOf(
            recipe("Mousse de chocolate", desserts.id, minutes = 20),
            recipe("Sopa de legumes", soups.id, minutes = 45, missing = 2),
            recipe("Arroz doce", desserts.id, minutes = 50),
            recipe("Ovos mexidos", minutes = 10),
            // A categoria apagada entretanto conta como nenhuma.
            recipe("Bacalhau com natas", "apagada"),
        )
        val categories = listOf(desserts, unused, soups)
        fun names(filter: RecipeFilter = RecipeFilter()) =
            recipeSections(recipes, categories, filter).map { section -> section.category?.name to section.recipes.map { it.name } }

        assertEquals(
            listOf(
                "Sopas" to listOf("Sopa de legumes"),
                "Sobremesas" to listOf("Arroz doce", "Mousse de chocolate"),
                null to listOf("Bacalhau com natas", "Ovos mexidos"),
            ),
            names(),
        )
        // A pesquisa encontra o nome da receita ou o da categoria
        assertEquals(listOf("Sobremesas" to listOf("Arroz doce", "Mousse de chocolate")), names(RecipeFilter(query = " SOBREM")))
        assertEquals(listOf(null to listOf("Ovos mexidos")), names(RecipeFilter(query = "ovos")))
        // "Tens tudo" e "Até 30 min"; sem tempo, não é rápida
        assertEquals(listOf("Sobremesas" to listOf("Mousse de chocolate"), null to listOf("Ovos mexidos")), names(RecipeFilter(quick = true)))
        assertEquals(
            listOf("Sobremesas" to listOf("Arroz doce", "Mousse de chocolate"), null to listOf("Bacalhau com natas", "Ovos mexidos")),
            names(RecipeFilter(ready = true)),
        )
        assertEquals(emptyList<Pair<String?, List<String>>>(), names(RecipeFilter(query = "lasanha")))
    }

    @Test
    fun `numa casa sem categorias nas receitas, é uma só secção sem título`() {
        val sections = recipeSections(listOf(recipe("Sopa"), recipe("Arroz")), listOf(NamedItemDto("sopas", "Sopas", 0)))
        assertEquals(listOf(RecipeSection(null, listOf(recipe("Arroz"), recipe("Sopa")), titled = false)), sections)
    }

    @Test
    fun `o endereço de onde veio abre-se só em http ou https, e sem esquema vai por https`() {
        assertEquals("https://www.pingodoce.pt/receitas/arroz", sourceLink(" https://www.pingodoce.pt/receitas/arroz "))
        assertEquals("http://blog.pt/sopa", sourceLink("http://blog.pt/sopa"))
        assertEquals("https://www.pingodoce.pt/receitas/arroz", sourceLink("www.pingodoce.pt/receitas/arroz"))
        for (text in listOf(null, "", "javascript:alert(1)", "file:///etc/passwd", "livro da avó", "ftp://site.pt/a", "receita")) {
            assertEquals(null, sourceLink(text), text)
        }
        assertEquals("pingodoce.pt", siteOf("https://www.pingodoce.pt/receitas/arroz?x=1"))
        assertEquals("blog.pt", siteOf("http://blog.pt"))
    }
}
