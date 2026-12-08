package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.recipes.IngredientAvailabilityDto
import io.github.leand12.grocy.recipes.RecipeAvailabilityDto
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
        assertEquals(listOf("açúcar" to "sup"), shortfall.listed)
    }
}
