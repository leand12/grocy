package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.ArchivedRequest
import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.plan.EntriesInput
import io.github.leand12.grocy.plan.MealEntryInput
import io.github.leand12.grocy.plan.MealPlanCellDto
import io.github.leand12.grocy.recipes.IngredientInput
import io.github.leand12.grocy.recipes.RecipeAvailabilityDto
import io.github.leand12.grocy.recipes.RecipeDto
import io.github.leand12.grocy.recipes.RecipeInput
import io.github.leand12.grocy.recipes.RecipeSummaryDto
import io.github.leand12.grocy.recipes.VarietyStockDto
import io.github.leand12.grocy.stock.BatchDto
import io.github.leand12.grocy.stock.CookInput
import io.github.leand12.grocy.stock.CookResultDto
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.MissingDto
import io.github.leand12.grocy.stock.PurchaseInput
import io.github.leand12.grocy.stock.StockSummaryDto
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecipeTest {

    @Test
    fun `criar e editar receitas com os ingredientes`() = recipeTest {
        val recipe = createRecipe(pancakes())
        assertEquals(listOf("4", "20"), listOf(recipe.servings, recipe.prepMinutes.toString()))
        assertEquals(
            listOf(Triple(flour, "250", null), Triple(milk, "500", unitId("l")), Triple(eggs, "2", null), Triple(thyme, null, null)),
            recipe.ingredients.map { Triple(it.productId, it.qty, it.unitId) },
        )
        assertEquals(listOf("Massa", "Massa", "Massa", null), recipe.ingredients.map { it.section })
        assertEquals(listOf("consume", "consume", "consume", "check"), recipe.ingredients.map { it.stockRule })
        assertEquals(listOf(RecipeSummaryDto(recipe.id, "Panquecas", "4", 20, null, false, missing = 4)), get("/recipes").body<List<RecipeSummaryDto>>())

        // Editar substitui tudo, ingredientes incluídos
        val edited = put("/recipes/${recipe.id}", RecipeInput("Panquecas", servings = "2.5", ingredients = listOf(IngredientInput(flour, qty = "100"))))
            .body<RecipeDto>()
        assertEquals(Triple("2.5", null, listOf("100")), Triple(edited.servings, edited.prepMinutes, edited.ingredients.map { it.qty }))

        assertError(HttpStatusCode.Conflict, "duplicate", post("/recipes", RecipeInput("panquecas")))
        for (servings in listOf("0", "1.234", "-1", "10000")) {
            assertError(HttpStatusCode.BadRequest, "invalid_servings", post("/recipes", RecipeInput("Crepes", servings = servings)))
        }
        val bad = listOf(
            "unit_not_convertible" to IngredientInput(flour, qty = "2", unitId = unitId("pc")),
            "invalid_quantity" to IngredientInput(flour, unitId = unitId("g")),
            "invalid_quantity" to IngredientInput(flour, qty = "0"),
            "invalid_reference" to IngredientInput(UUID.randomUUID().toString(), qty = "1"),
            "invalid_value" to IngredientInput(flour, stockRule = "usar"),
        )
        for ((code, ingredient) in bad) {
            assertError(HttpStatusCode.BadRequest, code, post("/recipes", RecipeInput("Crepes", ingredients = listOf(ingredient))))
        }
        assertError(HttpStatusCode.BadRequest, "invalid_value", post("/recipes", RecipeInput("Crepes", prepMinutes = -1)))
        assertError(HttpStatusCode.NotFound, "recipe_not_found", get("/recipes/${UUID.randomUUID()}"))
    }

    @Test
    fun `arquivar e apagar receitas`() = recipeTest {
        val recipe = createRecipe(pancakes()).id
        assertTrue(put("/recipes/$recipe/archived", ArchivedRequest(true)).body<RecipeDto>().archived)
        assertEquals(emptyList<RecipeSummaryDto>(), get("/recipes").body<List<RecipeSummaryDto>>())
        assertEquals(1, get("/recipes?includeArchived=true").body<List<RecipeSummaryDto>>().size)

        // No plano não se apaga
        db.sql("INSERT INTO meal_slot (id, name) VALUES ('$SLOT', 'Jantar')")
        db.sql("INSERT INTO meal_rotation (id, name, week_count, starts_on) VALUES ('$ROTATION', 'Inverno', 1, DATE '2026-11-30')")
        db.sql(
            """
            INSERT INTO meal_rotation_entry (rotation_id, week_count, week_index, weekday, slot_id, kind, recipe_id, servings)
            VALUES ('$ROTATION', 1, 0, 1, '$SLOT', 'recipe', '$recipe', 4)
            """,
        )
        assertError(HttpStatusCode.Conflict, "recipe_in_use", delete("/recipes/$recipe"))

        // Fora do plano apaga-se, e quem a cozinhou fica no histórico sem ela
        db.sql("DELETE FROM meal_rotation_entry")
        purchase(PurchaseInput(flour, qty = "1000"))
        val cooked = cook(recipe, CookInput()).batch!!
        assertEquals(HttpStatusCode.NoContent, delete("/recipes/$recipe").status)
        assertNull(get("/stock/batches").body<List<BatchDto>>().single { it.id == cooked.id }.recipeId)
        assertError(HttpStatusCode.NotFound, "recipe_not_found", delete("/recipes/$recipe"))
    }

    @Test
    fun `cada receita está numa categoria, ou em nenhuma`() = recipeTest {
        val desserts = post("/recipe-categories", NamedItemInput("Sobremesas")).body<NamedItemDto>().id
        val recipe = createRecipe(pancakes().copy(categoryId = desserts))
        assertEquals(desserts, recipe.categoryId)
        assertEquals(listOf(desserts), get("/recipes").body<List<RecipeSummaryDto>>().map { it.categoryId })

        assertError(HttpStatusCode.BadRequest, "invalid_reference", post("/recipes", RecipeInput("Crepes", categoryId = UUID.randomUUID().toString())))
        assertError(HttpStatusCode.BadRequest, "invalid_id", post("/recipes", RecipeInput("Crepes", categoryId = "sobremesas")))

        // Editar sem a categoria tira-a, como os outros campos
        assertNull(put("/recipes/${recipe.id}", pancakes()).body<RecipeDto>().categoryId)

        // Apagar a categoria deixa a receita sem ela
        put("/recipes/${recipe.id}", pancakes().copy(categoryId = desserts))
        assertEquals(HttpStatusCode.NoContent, delete("/recipe-categories/$desserts").status)
        assertNull(get("/recipes/${recipe.id}").body<RecipeDto>().categoryId)
    }

    @Test
    fun `a disponibilidade diz o que é preciso para N porções e se o stock chega`() = recipeTest {
        val recipe = createRecipe(pancakes()).id
        purchase(PurchaseInput(flour, qty = "1000"))
        purchase(PurchaseInput(milk, qty = "300"))
        purchase(PurchaseInput(thyme))

        val forFour = availability(recipe, 4)
        assertFalse(forFour.allAvailable)
        // A lista diz quantos faltam, para as porções da receita: o leite e os ovos
        assertEquals(listOf(2), get("/recipes").body<List<RecipeSummaryDto>>().map { it.missing })
        assertEquals(
            listOf(Triple("250", "1000", true), Triple("500", "300", false), Triple("2", "0", false), Triple(null, null, true)),
            forFour.ingredients.map { Triple(it.needed, it.inStock, it.enough) },
        )

        // Para duas porções, o leite chega; faltam os ovos
        assertEquals(listOf(true, true, false, true), availability(recipe, 2).ingredients.map { it.enough })
        purchase(PurchaseInput(eggs, qty = "1"))
        assertTrue(availability(recipe, 2).allAvailable)

        // O mesmo produto em duas secções soma-se
        val cake = createRecipe(
            RecipeInput(
                "Bolo",
                ingredients = listOf(IngredientInput(flour, qty = "600", section = "Massa"), IngredientInput(flour, qty = "600", section = "Cobertura")),
            ),
        ).id
        assertEquals(listOf(false, false), availability(cake, 1).ingredients.map { it.enough })
        assertError(HttpStatusCode.BadRequest, "invalid_servings", get("/recipes/$recipe/availability?servings=0"))
    }

    @Test
    fun `cozinhar desconta os ingredientes e diz o que faltava`() = recipeTest {
        val recipe = createRecipe(pancakes()).id
        purchase(PurchaseInput(flour, qty = "1000"))
        purchase(PurchaseInput(milk, qty = "2000", barcodeId = mimosa))
        purchase(PurchaseInput(eggs, qty = "1"))
        purchase(PurchaseInput(thyme))

        val result = cook(recipe, CookInput())
        val batch = result.batch!!
        assertEquals(recipe, batch.recipeId)
        // Os ovos não chegavam: desconta o que havia e avisa
        assertEquals(listOf(MissingDto(eggs, "2", "1")), result.missing)
        val summary = get("/stock").body<List<StockSummaryDto>>().associateBy { it.productId }
        assertEquals("750", summary.getValue(flour).qty)
        // O leite começado ficou aberto, e o tomilho (por presença) não se desconta
        assertEquals("1500" to "500", summary.getValue(milk).let { it.qty to it.openedQty })
        assertEquals(setOf(flour, milk, thyme), summary.keys)

        // Desfaz-se como qualquer outro batch
        assertEquals(HttpStatusCode.OK, client.post("/api/v1/stock/batches/${batch.id}/undo") { bearer(token) }.status)
        assertEquals("1000", get("/stock").body<List<StockSummaryDto>>().single { it.productId == flour }.qty)

        // Meia receita
        cook(recipe, CookInput(servings = "2"))
        assertEquals("875", get("/stock").body<List<StockSummaryDto>>().single { it.productId == flour }.qty)
    }

    @Test
    fun `cozinhar sem nada a descontar não cria um batch`() = recipeTest {
        val salad = createRecipe(RecipeInput("Salada", ingredients = listOf(IngredientInput(thyme, qty = "2"), IngredientInput(flour, stockRule = "check")))).id
        val nothing = post("/recipes/$salad/cook", CookInput())
        assertEquals(HttpStatusCode.OK, nothing.status)
        assertEquals(CookResultDto(null, emptyList()), nothing.body<CookResultDto>())

        // Sem stock nenhum, também não há batch, mas diz o que faltava
        val recipe = createRecipe(pancakes()).id
        val empty = post("/recipes/$recipe/cook", CookInput()).body<CookResultDto>()
        assertNull(empty.batch)
        assertEquals(listOf(flour, milk, eggs).sorted(), empty.missing.map { it.productId }.sorted())

        assertError(HttpStatusCode.BadRequest, "invalid_servings", post("/recipes/$recipe/cook", CookInput(servings = "0")))
        assertError(HttpStatusCode.NotFound, "recipe_not_found", post("/recipes/${UUID.randomUUID()}/cook", CookInput()))
    }

    @Test
    fun `cozinhar para uma refeição do plano marca-a como feita, uma só vez`() = recipeTest {
        val recipe = createRecipe(pancakes()).id
        val salad = createRecipe(RecipeInput("Salada", ingredients = listOf(IngredientInput(thyme, stockRule = "check")))).id
        val lunch = post("/meal-slots", NamedItemInput("Almoço")).body<NamedItemDto>().id
        val dinner = post("/meal-slots", NamedItemInput("Jantar", sortOrder = 1)).body<NamedItemDto>().id
        val today = TODAY.toString()
        put("/meal-plan/$today/$lunch", EntriesInput(listOf(MealEntryInput("recipe", recipeId = salad, servings = "2"))))
        put("/meal-plan/$today/$dinner", EntriesInput(listOf(MealEntryInput("recipe", recipeId = recipe, servings = "4"))))
        purchase(PurchaseInput(flour, qty = "1000"))
        suspend fun done() = get("/meal-plan?from=$today&to=$today").body<List<MealPlanCellDto>>().associate { it.slotId to it.done?.batchId }

        // A refeição vem com a data e a refeição do dia, e a receita tem de estar nela.
        assertError(HttpStatusCode.BadRequest, "invalid_meal", post("/recipes/$recipe/cook", CookInput(mealDate = today)))
        assertError(HttpStatusCode.BadRequest, "recipe_not_planned", post("/recipes/$recipe/cook", CookInput(mealDate = today, slotId = lunch)))

        // Sem nada a descontar, o batch do almoço cria-se na mesma, porque é ele que o marca, e aparece no histórico.
        val dinnerBatch = cook(recipe, CookInput(mealDate = today, slotId = dinner)).batch!!
        val lunchBatch = cook(salad, CookInput(mealDate = today, slotId = lunch)).batch!!
        assertTrue(lunchBatch.movements.isEmpty())
        assertEquals(mapOf(lunch to lunchBatch.id, dinner to dinnerBatch.id), done())
        assertTrue(lunchBatch.id in get("/stock/batches").body<List<BatchDto>>().map { it.id })

        // Outra vez para o jantar, não; sem a refeição, sim, e não marca nada.
        assertError(HttpStatusCode.Conflict, "meal_already_done", post("/recipes/$recipe/cook", CookInput(mealDate = today, slotId = dinner)))
        cook(recipe, CookInput())
        assertEquals(dinnerBatch.id, done()[dinner])

        // Desfazer o "Cozinhei" desmarca a refeição, que se pode fazer outra vez.
        assertEquals(HttpStatusCode.OK, client.post("/api/v1/stock/batches/${lunchBatch.id}/undo") { bearer(token) }.status)
        assertNull(done()[lunch])
        cook(salad, CookInput(mealDate = today, slotId = lunch))
    }

    @Test
    fun `um ingrediente genérico aceita a família, e a variedade escolhe-se ao cozinhar`() = recipeTest {
        val grams = unitId("g")
        val rice = api.createProduct(ProductInput("Arroz", dimension = "mass", displayUnitId = grams)).product.id
        val arborio = api.createProduct(ProductInput("Arbóreo", parentId = rice, dimension = "mass", displayUnitId = grams)).product.id
        val basmati = api.createProduct(ProductInput("Basmati", parentId = rice, dimension = "mass", displayUnitId = grams)).product.id
        val arborioLot = purchase(PurchaseInput(arborio, qty = "300", dateMode = "label", dueDate = TODAY.plusDays(30).toString())).body<BatchDto>().lots.single().id
        purchase(PurchaseInput(basmati, qty = "500", dateMode = "label", dueDate = TODAY.plusDays(60).toString()))

        // O risotto pede o arbóreo, e o resto da receita qualquer arroz: o arbóreo é servido primeiro
        val recipe = createRecipe(
            RecipeInput(
                "Risotto e arroz de acompanhar",
                servings = "2",
                ingredients = listOf(IngredientInput(arborio, qty = "200"), IngredientInput(rice, qty = "400")),
            ),
        ).id
        val lines = availability(recipe, 2).ingredients.associateBy { it.productId }
        assertEquals(Triple("300", true, emptyList<VarietyStockDto>()), lines.getValue(arborio).let { Triple(it.inStock, it.enough, it.varieties) })
        // Ficam 100 g de arbóreo e 500 g de basmati para o "Arroz"; o arbóreo expira primeiro
        assertEquals("600" to true, lines.getValue(rice).let { it.inStock to it.enough })
        assertEquals(
            listOf(VarietyStockDto(arborio, "300"), VarietyStockDto(basmati, "500")),
            lines.getValue(rice).varieties,
        )
        assertFalse(availability(recipe, 4).allAvailable)

        // Ao cozinhar, o "Arroz" pode tirar só do basmati; fora da família, não
        assertError(HttpStatusCode.BadRequest, "not_in_family", post("/recipes/$recipe/cook", CookInput(choices = mapOf(rice to flour))))
        val cooked = cook(recipe, CookInput(choices = mapOf(rice to basmati)))
        assertEquals(emptyList<MissingDto>(), cooked.missing)
        val left = get("/stock/lots?includeEmpty=true").body<List<LotDto>>().filter { it.productId != flour }.associate { it.productId to it.qty }
        assertEquals(mapOf(arborio to "100", basmati to "100"), left)

        // Sem escolha, o "Arroz" tira pela ordem de uso da família, depois de servido o arbóreo
        purchase(PurchaseInput(basmati, qty = "500", dateMode = "label", dueDate = TODAY.plusDays(60).toString()))
        val second = cook(recipe, CookInput(servings = "1"))
        assertEquals(emptyList<MissingDto>(), second.missing)
        assertEquals("0", get("/stock/lots?includeEmpty=true").body<List<LotDto>>().single { it.id == arborioLot }.qty)
    }

    @Test
    fun `as receitas exigem autenticação`() = apiTest {
        firstUserToken()
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/recipes").status)
    }

    private companion object {
        const val SLOT = "01900000-0000-7000-8000-000000000080"
        const val ROTATION = "01900000-0000-7000-8000-000000000081"
    }
}

/** Testes com quatro produtos: farinha (g), leite (l, 3 dias depois de aberto), ovos (un) e tomilho (por presença). */
private fun recipeTest(block: suspend RecipeApi.() -> Unit) = loggedInTest {
    val flour = createProduct(ProductInput("Farinha", dimension = "mass", displayUnitId = unitId("g"))).product.id
    val milk = createProduct(ProductInput("Leite", dimension = "volume", displayUnitId = unitId("l"), dueRules = listOf(DueRuleInput("open", 3)))).product.id
    val mimosa = post("/products/$milk/barcodes", BarcodeInput("5601234000001", packQty = "1000")).body<BarcodeDto>().id
    val eggs = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id
    val thyme = createProduct(ProductInput("Tomilho", dimension = "mass", stockMode = "presence", displayUnitId = unitId("g"))).product.id
    RecipeApi(this, flour, milk, mimosa, eggs, thyme).block()
}

private class RecipeApi(api: LoggedInApi, val flour: String, val milk: String, val mimosa: String, val eggs: String, val thyme: String) {
    val client = api.client
    val db = api.db
    val token = api.token
    val api = api

    suspend inline fun <reified T> post(path: String, body: T): HttpResponse = api.post(path, body)

    suspend inline fun <reified T> put(path: String, body: T): HttpResponse = api.put(path, body)

    suspend fun get(path: String): HttpResponse = api.get(path)

    suspend fun delete(path: String): HttpResponse = api.delete(path)

    suspend fun unitId(code: String) = api.unitId(code)

    /** Panquecas para 4: farinha, leite e ovos descontam-se; o tomilho só se verifica. */
    suspend fun pancakes() = RecipeInput(
        "Panquecas",
        servings = "4",
        prepMinutes = 20,
        ingredients = listOf(
            IngredientInput(flour, qty = "250", section = "Massa"),
            IngredientInput(milk, qty = "0.5", unitId = unitId("l"), section = "Massa"),
            IngredientInput(eggs, qty = "2", section = " Massa "),
            IngredientInput(thyme, stockRule = "check", note = "a gosto"),
        ),
    )

    suspend fun createRecipe(input: RecipeInput): RecipeDto {
        val response = post("/recipes", input)
        assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
        return response.body()
    }

    suspend fun purchase(input: PurchaseInput) =
        post("/stock/purchase", input).also { assertEquals(HttpStatusCode.Created, it.status, it.bodyAsText()) }

    suspend fun cook(recipe: String, input: CookInput): CookResultDto {
        val response = post("/recipes/$recipe/cook", input)
        assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
        return response.body()
    }

    suspend fun availability(recipe: String, servings: Int): RecipeAvailabilityDto =
        get("/recipes/$recipe/availability?servings=$servings").body()

}
