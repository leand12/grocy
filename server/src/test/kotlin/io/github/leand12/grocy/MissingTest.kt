package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.ArchivedRequest
import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.plan.EntriesInput
import io.github.leand12.grocy.plan.MealEntryInput
import io.github.leand12.grocy.plan.RotationDto
import io.github.leand12.grocy.plan.RotationInput
import io.github.leand12.grocy.recipes.IngredientInput
import io.github.leand12.grocy.recipes.RecipeDto
import io.github.leand12.grocy.recipes.RecipeInput
import io.github.leand12.grocy.shopping.MissingLineDto
import io.github.leand12.grocy.shopping.RefreshInput
import io.github.leand12.grocy.shopping.RefreshResultDto
import io.github.leand12.grocy.shopping.ShoppingListDto
import io.github.leand12.grocy.shopping.ShoppingListItemDto
import io.github.leand12.grocy.stock.ApplyInput
import io.github.leand12.grocy.stock.ApplyResultDto
import io.github.leand12.grocy.stock.CookInput
import io.github.leand12.grocy.stock.CookResultDto
import io.github.leand12.grocy.stock.ItemVersion
import io.github.leand12.grocy.stock.PurchaseInput
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import java.util.UUID
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Hoje é domingo, 29 de novembro de 2026; por omissão, o horizonte vai até sábado, 5 de dezembro. */
class MissingTest {

    @Test
    fun `as refeições do plano pedem o que o stock não cobre, arredondado a embalagens`() = loggedInTest {
        val list = list("Continente")
        val dinner = post("/meal-slots", NamedItemInput("Jantar")).body<NamedItemDto>().id
        val flour = product(ProductInput("Farinha", dimension = "mass", displayUnitId = unitId("g")), pack = "1000")
        val milk = product(ProductInput("Leite", dimension = "volume", displayUnitId = unitId("l")), pack = "1000")
        val eggs = product(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc")), pack = "6")
        val thyme = product(ProductInput("Tomilho", dimension = "mass", stockMode = "presence", displayUnitId = unitId("g")))
        val salt = product(ProductInput("Sal", dimension = "mass", displayUnitId = unitId("g")))
        val pancakes = post(
            "/recipes",
            RecipeInput(
                "Panquecas",
                servings = "4",
                ingredients = listOf(
                    IngredientInput(flour, qty = "250"),
                    IngredientInput(milk, qty = "500"),
                    IngredientInput(eggs, qty = "2"),
                    IngredientInput(thyme, qty = "2", stockRule = "check"),
                    IngredientInput(salt),
                ),
            ),
        ).body<RecipeDto>().id

        // Segunda: panquecas para 8; quarta: um copo de leite
        val rotation = post("/meal-rotations", RotationInput("Inverno", 1, "2026-11-30")).body<RotationDto>().id
        put("/meal-rotations/$rotation/cells/0/1/$dinner", EntriesInput(listOf(MealEntryInput("recipe", recipeId = pancakes, servings = "8"))))
        put("/meal-rotations/$rotation/cells/0/3/$dinner", EntriesInput(listOf(MealEntryInput("product", productId = milk, qty = "250"))))

        // O leite que há expira na terça: serve na segunda, mas o que sobra já não serve na quarta
        purchase(PurchaseInput(flour, qty = "300"))
        purchase(PurchaseInput(milk, qty = "1500", dateMode = "label", dueDate = "2026-12-01"))
        purchase(PurchaseInput(salt, qty = "1000"))

        val result = refresh(RefreshInput(list))
        assertEquals("2026-12-05" to listOf(4, 0, 0), result.until to listOf(result.created, result.updated, result.deleted))
        assertEquals(
            listOf(
                Line(flour, "200", "0", "1000"),
                Line(milk, "250", "0", "1000"),
                Line(eggs, "4", "0", "6"),
                Line(thyme, null, null, null),
            ),
            result.lines.map { it.toLine() }.sortedBy { listOf(flour, milk, eggs, thyme).indexOf(it.productId) },
        )

        val auto = autoItems()
        assertEquals(setOf(flour to "1000", milk to "1000", eggs to "6", thyme to null), auto.map { it.productId to it.qty }.toSet())
        assertEquals(setOf(list), auto.map { it.listId }.toSet())
        assertEquals(unitId("l"), auto.single { it.productId == milk }.unitId)
        assertEquals(result.lines.mapNotNull { it.itemId }.toSet(), auto.map { it.id }.toSet())

        // Para lá do horizonte, o leite de quarta já não conta
        assertEquals(setOf(flour, eggs, thyme), refresh(RefreshInput(list, until = "2026-11-30")).lines.map { it.productId }.toSet())
    }

    @Test
    fun `o stock mínimo, manter em casa, e o que já está na lista conta como coberto`() = loggedInTest {
        val list = list("Continente")
        val milk = product(ProductInput("Leite", dimension = "volume", displayUnitId = unitId("l"), minStock = "2000"), pack = "1000")
        val oil = product(ProductInput("Azeite", dimension = "volume", displayUnitId = unitId("l"), minStock = "500"))
        val eggs = product(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"), minStock = "12"), pack = "6")
        val salt = product(ProductInput("Sal", dimension = "mass", stockMode = "presence", keepInStock = true, displayUnitId = unitId("g")))
        val pepper = product(ProductInput("Pimenta", dimension = "mass", stockMode = "presence", keepInStock = true, displayUnitId = unitId("g")))
        val old = product(ProductInput("Leite com chocolate", dimension = "volume", displayUnitId = unitId("l"), minStock = "1000"))
        put("/products/$old/archived", ArchivedRequest(true))

        purchase(PurchaseInput(milk, qty = "500"))
        // O azeite que há expira antes da próxima ida às compras: não conta para o stock mínimo
        purchase(PurchaseInput(oil, qty = "750", dateMode = "label", dueDate = "2026-12-01"))
        createItem(fields { put("listId", list); put("productId", milk); put("qty", "1000") })
        createItem(fields { put("listId", list); put("productId", eggs) })
        createItem(fields { put("listId", list); put("productId", pepper) })

        val lines = refresh(RefreshInput(list)).lines.associateBy { it.productId }
        assertEquals(Line(milk, "1500", "1000", "1000"), lines.getValue(milk).toLine())
        assertEquals(Line(oil, "500", "0", "500"), lines.getValue(oil).toLine())
        // Um item sem quantidade conta como uma embalagem do código preferido
        assertEquals(Line(eggs, "12", "6", "6"), lines.getValue(eggs).toLine())
        assertEquals(Line(salt, null, null, null), lines.getValue(salt).toLine())
        // A pimenta já está na lista: não há item automático
        assertNull(lines.getValue(pepper).itemId)
        assertEquals(setOf(milk, oil, eggs, salt, pepper), lines.keys)
        assertEquals(setOf(milk, oil, eggs, salt), autoItems().map { it.productId }.toSet())
    }

    @Test
    fun `as variedades são servidas primeiro, e os itens delas cobrem o pai`() = loggedInTest {
        val list = list("Continente")
        val dinner = post("/meal-slots", NamedItemInput("Jantar")).body<NamedItemDto>().id
        val grams = unitId("g")
        val rice = product(ProductInput("Arroz", dimension = "mass", displayUnitId = grams, minStock = "1000"))
        val arborio = product(ProductInput("Arroz arbóreo", parentId = rice, dimension = "mass", displayUnitId = grams), pack = "1000")
        val basmati = product(ProductInput("Arroz basmati", parentId = rice, dimension = "mass", displayUnitId = grams), pack = "500")
        val risotto = post("/recipes", RecipeInput("Risotto", servings = "2", ingredients = listOf(IngredientInput(arborio, qty = "300"))))
            .body<RecipeDto>().id

        // Segunda: 400 g de qualquer arroz; quarta: o risotto, que só aceita o arbóreo
        val rotation = post("/meal-rotations", RotationInput("Inverno", 1, "2026-11-30")).body<RotationDto>().id
        put("/meal-rotations/$rotation/cells/0/1/$dinner", EntriesInput(listOf(MealEntryInput("product", productId = rice, qty = "400"))))
        put("/meal-rotations/$rotation/cells/0/3/$dinner", EntriesInput(listOf(MealEntryInput("recipe", recipeId = risotto, servings = "2"))))

        // O arbóreo expira primeiro. Se a segunda o gastasse, faltava arbóreo na quarta.
        purchase(PurchaseInput(arborio, qty = "500", dateMode = "label", dueDate = "2026-12-03"))
        purchase(PurchaseInput(basmati, qty = "200", dateMode = "label", dueDate = "2026-12-10"))
        // 500 g de basmati na lista: não são precisos para o basmati, por isso cobrem o arroz
        createItem(fields { put("listId", list); put("productId", basmati); put("qty", "500") })

        // Sobram 0 g da família no fim do horizonte (o arbóreo já não serve), e o stock mínimo é 1 kg.
        // Um pai sem códigos seus arredonda à embalagem da família.
        val lines = refresh(RefreshInput(list)).lines.associateBy { it.productId }
        assertEquals(setOf(rice), lines.keys)
        assertEquals(Line(rice, "1000", "500", "1000"), lines.getValue(rice).toLine())
        assertEquals(setOf(rice to "1000"), autoItems().map { it.productId to it.qty }.toSet())
    }

    @Test
    fun `atualizar outra vez acerta os itens automáticos`() = loggedInTest {
        val list = list("Continente")
        val lidl = list("Lidl")
        val milk = product(ProductInput("Leite", dimension = "volume", displayUnitId = unitId("l"), minStock = "1000"), pack = "1000")
        val eggs = product(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"), minStock = "6"), pack = "6")
        assertEquals(listOf(2, 0, 0), refresh(RefreshInput(list)).counts())

        // Comprar 400 ml não muda o arredondamento: nada a atualizar
        purchase(PurchaseInput(milk, qty = "400"))
        assertEquals(listOf(0, 0, 0), refresh(RefreshInput(list)).counts())
        put("/products/$milk", ProductInput("Leite", dimension = "volume", displayUnitId = unitId("l"), minStock = "3000"))
        assertEquals(listOf(0, 1, 0), refresh(RefreshInput(list)).counts())
        val milkItem = autoItems().single { it.productId == milk }
        assertEquals("3000" to "auto", milkItem.qty to milkItem.source)

        // Movido para outra lista, continua lá e continua automático; no carrinho, não se mexe
        patch("/shopping-list-items/${milkItem.id}", fields { put("listId", lidl) })
        val eggItem = autoItems().single { it.productId == eggs }
        patch("/shopping-list-items/${eggItem.id}", fields { put("inCart", true) })
        put("/products/$eggs", ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"), minStock = "24"))
        assertEquals(listOf(0, 0, 0), refresh(RefreshInput(list)).counts())
        assertEquals(setOf(lidl to "3000", list to "6"), autoItems().map { it.listId to it.qty }.toSet())

        // Com stock que chegue, o leite deixa de faltar e o item apaga-se; o do carrinho fica
        purchase(PurchaseInput(milk, qty = "3000"))
        assertEquals(listOf(0, 0, 1), refresh(RefreshInput(list)).counts())
        assertEquals(listOf(eggs), autoItems().map { it.productId })

        // Um item automático editado passa a manual e só conta como coberto
        purchase(PurchaseInput(eggs, qty = "24"))
        patch("/shopping-list-items/${eggItem.id}", fields { put("inCart", false) })
        patch("/shopping-list-items/${eggItem.id}", fields { put("qty", "12") })
        put("/products/$eggs", ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"), minStock = "30"))
        val result = refresh(RefreshInput(list))
        assertEquals(Line(eggs, "6", "12", "0"), result.lines.single().toLine())
        assertEquals(emptyList<ShoppingListItemDto>(), autoItems())
    }

    @Test
    fun `desfazer uma compra apaga o item automático que o cálculo criou entretanto`() = loggedInTest {
        val list = list("Continente")
        val milk = product(ProductInput("Leite", dimension = "volume", displayUnitId = unitId("l"), minStock = "3000"), pack = "1000")
        refresh(RefreshInput(list))
        val old = autoItems().single()
        patch("/shopping-list-items/${old.id}", fields { put("inCart", true) })
        val bought = applyCarted()

        // O stock mínimo subiu: o cálculo cria outro item automático para o leite
        put("/products/$milk", ProductInput("Leite", dimension = "volume", displayUnitId = unitId("l"), minStock = "5000"))
        refresh(RefreshInput(list))
        assertEquals(listOf("2000"), autoItems().map { it.qty })

        // Desfazer devolve o antigo, riscado, e apaga o novo, calculado a partir de um stock que já não existe
        undo(bought)
        assertEquals(listOf(Triple(old.id, true, "auto")), autoItems().map { Triple(it.id, it.inCart, it.source) })

        // Se o novo já estiver no carrinho, fica, e o antigo volta como manual
        val again = applyCarted()
        refresh(RefreshInput(list))
        val newer = autoItems().single()
        patch("/shopping-list-items/${newer.id}", fields { put("inCart", true) })
        undo(again)
        val items = get("/shopping-list-items").body<List<ShoppingListItemDto>>().associate { it.id to it.source }
        assertEquals(mapOf(old.id to "manual", newer.id to "auto"), items)
    }

    @Test
    fun `uma refeição feita já não conta, até se desfazer o cozinhei`() = loggedInTest {
        val list = list("Continente")
        val dinner = post("/meal-slots", NamedItemInput("Jantar")).body<NamedItemDto>().id
        val flour = product(ProductInput("Farinha", dimension = "mass", displayUnitId = unitId("g")), pack = "1000")
        val bread = post("/recipes", RecipeInput("Pão", ingredients = listOf(IngredientInput(flour, qty = "500")))).body<RecipeDto>().id
        put("/meal-plan/$TODAY/$dinner", EntriesInput(listOf(MealEntryInput("recipe", recipeId = bread, servings = "1"))))
        purchase(PurchaseInput(flour, qty = "500"))
        assertEquals(emptyList<String>(), refresh(RefreshInput(list)).lines.map { it.productId })

        // Cozinhou-se o jantar de hoje: a farinha acabou, mas o jantar já não a pede.
        val cooked = post("/recipes/$bread/cook", CookInput(mealDate = TODAY.toString(), slotId = dinner))
        assertEquals(HttpStatusCode.Created, cooked.status, cooked.bodyAsText())
        assertEquals(emptyList<String>(), refresh(RefreshInput(list)).lines.map { it.productId })

        // Desfeito o "Cozinhei", a farinha volta e o jantar volta a contar com ela.
        undo(cooked.body<CookResultDto>().batch!!.id)
        assertEquals(emptyList<String>(), refresh(RefreshInput(list)).lines.map { it.productId })
    }

    @Test
    fun `o horizonte e a lista têm de ser válidos`() = loggedInTest {
        val list = list("Continente")
        assertError(HttpStatusCode.BadRequest, "invalid_reference", post("/shopping-lists/refresh", RefreshInput(UUID.randomUUID().toString())))
        assertError(HttpStatusCode.BadRequest, "invalid_range", post("/shopping-lists/refresh", RefreshInput(list, until = "2026-11-28")))
        assertError(HttpStatusCode.BadRequest, "invalid_range", post("/shopping-lists/refresh", RefreshInput(list, until = "2027-01-30")))
        assertEquals(RefreshResultDto("2026-11-29", 0, 0, 0, emptyList()), refresh(RefreshInput(list, until = "2026-11-29")))
    }

    @Test
    fun `atualizar com o que falta exige autenticação`() = apiTest {
        firstUserToken()
        assertEquals(HttpStatusCode.Unauthorized, client.post("/api/v1/shopping-lists/refresh") { json(RefreshInput(UUID.randomUUID().toString())) }.status)
    }
}

private data class Line(val productId: String, val missing: String?, val covered: String?, val toBuy: String?)

private fun MissingLineDto.toLine() = Line(productId, missing, covered, toBuy)

private fun RefreshResultDto.counts() = listOf(created, updated, deleted)

private suspend fun LoggedInApi.list(name: String): String = post("/shopping-lists", fields { put("name", name) }).body<ShoppingListDto>().id

/** Um produto; com [pack], também um código de barras com essa embalagem. */
private suspend fun LoggedInApi.product(input: ProductInput, pack: String? = null): String {
    val id = createProduct(input).product.id
    if (pack != null) post("/products/$id/barcodes", BarcodeInput(id.replace("-", ""), packQty = pack)).body<BarcodeDto>()
    return id
}

private suspend fun LoggedInApi.purchase(input: PurchaseInput) {
    val response = post("/stock/purchase", input)
    assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
}

private suspend fun LoggedInApi.refresh(input: RefreshInput): RefreshResultDto {
    val response = post("/shopping-lists/refresh", input)
    assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
    return response.body()
}

private suspend fun LoggedInApi.autoItems() = get("/shopping-list-items").body<List<ShoppingListItemDto>>().filter { it.source == "auto" }

/** Aplica todos os itens riscados e devolve o id do batch. */
private suspend fun LoggedInApi.applyCarted(): String {
    val carted = get("/shopping-list-items").body<List<ShoppingListItemDto>>().filter { it.inCart }
    val response = post("/shopping-lists/apply", ApplyInput(carted.map { ItemVersion(it.id, it.version) }))
    assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
    return response.body<ApplyResultDto>().batch.id
}

private suspend fun LoggedInApi.undo(batchId: String) {
    val response = client.post("/api/v1/stock/batches/$batchId/undo") { bearer(token) }
    assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
}
