package io.github.leand12.grocy

import io.github.leand12.grocy.auth.MeResponse
import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.catalog.ProductUnitInput
import io.github.leand12.grocy.shopping.ShoppingListDto
import io.github.leand12.grocy.shopping.ShoppingListItemDto
import io.github.leand12.grocy.stock.ApplyInput
import io.github.leand12.grocy.stock.ItemVersion
import io.github.leand12.grocy.sync.Hlc
import io.github.leand12.grocy.sync.PushInput
import io.github.leand12.grocy.sync.SyncOp
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

class ShoppingTest {

    @Test
    fun `listas`() = loggedInTest {
        val continente = post("/stores", NamedItemInput("Continente")).body<NamedItemDto>().id
        val list = createList(fields { put("name", " Continente "); put("storeId", continente) })
        assertEquals(Triple("Continente", continente, 0), Triple(list.name, list.storeId, list.sortOrder))
        assertEquals(setOf("name", "store"), list.fieldClock.keys)

        // Só muda o que vem no pedido
        val renamed = patch("/shopping-lists/${list.id}", fields { put("name", "Continente Bom Dia"); put("sortOrder", 2) }).body<ShoppingListDto>()
        assertEquals(Triple("Continente Bom Dia", continente, 2), Triple(renamed.name, renamed.storeId, renamed.sortOrder))
        assertEquals(listOf(renamed), get("/shopping-lists").body<List<ShoppingListDto>>())

        assertError(HttpStatusCode.BadRequest, "invalid_name", post("/shopping-lists", fields { put("name", "  ") }))
        assertError(HttpStatusCode.BadRequest, "incomplete", post("/shopping-lists", fields { put("sortOrder", 1) }))
        assertError(HttpStatusCode.BadRequest, "invalid_field", post("/shopping-lists", fields { put("name", "Lidl"); put("cor", "azul") }))
        assertError(HttpStatusCode.BadRequest, "invalid_field", post("/shopping-lists", fields { put("name", "Lidl"); put("sortOrder", "1") }))
        assertError(HttpStatusCode.BadRequest, "invalid_reference", patch("/shopping-lists/${list.id}", fields { put("storeId", UUID.randomUUID().toString()) }))
        assertError(HttpStatusCode.NotFound, "list_not_found", patch("/shopping-lists/${UUID.randomUUID()}", fields { put("name", "Lidl") }))

        // Apagar uma lista apaga os itens
        val item = createItem(fields { put("listId", list.id); put("freeText", "pão") })
        assertEquals(HttpStatusCode.NoContent, delete("/shopping-lists/${list.id}").status)
        assertError(HttpStatusCode.NotFound, "item_not_found", patch("/shopping-list-items/${item.id}", fields { put("note", "x") }))
        assertError(HttpStatusCode.NotFound, "list_not_found", delete("/shopping-lists/${list.id}"))
    }

    @Test
    fun `itens com produto ou texto livre`() = loggedInTest {
        val list = createList(fields { put("name", "Continente") }).id
        val milk = createProduct(ProductInput("Leite meio-gordo", dimension = "volume", displayUnitId = unitId("l"))).product.id
        val eggs = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id
        val mimosa = post("/products/$milk/barcodes", BarcodeInput("5601234000001", packQty = "1000")).body<BarcodeDto>().id
        val dozen = post("/products/$eggs/barcodes", BarcodeInput("5609999000006", packQty = "12")).body<BarcodeDto>().id

        val liter = unitId("l")
        val item = createItem(fields { put("listId", list); put("productId", milk); put("qty", "2000"); put("unitId", liter) })
        assertEquals(listOf("2000", liter, "manual"), listOf(item.qty, item.unitId, item.source))
        assertEquals(setOf("list", "content", "qty"), item.fieldClock.keys)

        // Riscar regista quando e quem; o código e o preço são outro grupo
        val me = me(token).body<MeResponse>().user.id
        val carted = updateItem(item.id, fields { put("inCart", true); put("barcodeId", mimosa); put("price", "1.78") })
        assertEquals(Triple(true, me, "1.78"), Triple(carted.inCart, carted.cartedBy, carted.price))
        assertEquals(TODAY.atTime(12, 0).atOffset(ZoneOffset.UTC).toInstant(), OffsetDateTime.parse(carted.cartedAt).toInstant())
        val uncarted = updateItem(item.id, fields { put("inCart", false) })
        assertEquals(Triple(false, null, null), Triple(uncarted.inCart, uncarted.cartedAt, uncarted.cartedBy))
        assertEquals(mimosa, uncarted.barcodeId)

        // Mudar de produto deixa cair o código do outro produto; a unidade que já não converte também
        val asEggs = updateItem(item.id, fields { put("productId", eggs) })
        assertEquals(listOf(eggs, "2000", null, null), listOf(asEggs.productId, asEggs.qty, asEggs.unitId, asEggs.barcodeId))
        updateItem(item.id, fields { put("barcodeId", dozen); put("price", "2.49") })
        // Passar a texto livre tira a quantidade e o código
        val asText = updateItem(item.id, fields { put("freeText", "ovos do campo") })
        assertEquals(listOf(null, "ovos do campo", null, null, "2.49"), listOf(asText.productId, asText.freeText, asText.qty, asText.barcodeId, asText.price))

        assertError(HttpStatusCode.BadRequest, "invalid_content", updateItemResponse(item.id, fields { put("productId", milk); put("freeText", "leite") }))
        assertError(HttpStatusCode.BadRequest, "invalid_content", updateItemResponse(item.id, fields { put("productId", JsonNull) }))
        assertError(HttpStatusCode.BadRequest, "incomplete", post("/shopping-list-items", fields { put("listId", list) }))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", updateItemResponse(item.id, fields { put("qty", "0") }))
        assertError(HttpStatusCode.BadRequest, "invalid_price", updateItemResponse(item.id, fields { put("pricePerQty", "1000") }))
        assertError(HttpStatusCode.BadRequest, "invalid_field", updateItemResponse(item.id, fields { put("inCart", "sim") }))
        assertError(
            HttpStatusCode.BadRequest,
            "invalid_reference",
            post("/shopping-list-items", fields { put("listId", UUID.randomUUID().toString()); put("freeText", "pão") }),
        )
        assertError(HttpStatusCode.BadRequest, "invalid_reference", updateItemResponse(item.id, fields { put("productId", UUID.randomUUID().toString()) }))
        assertError(HttpStatusCode.NotFound, "item_not_found", updateItemResponse(UUID.randomUUID().toString(), fields { put("note", "x") }))

        assertEquals(HttpStatusCode.NoContent, delete("/shopping-list-items/${item.id}").status)
        assertEquals(emptyList<ShoppingListItemDto>(), items())
    }

    @Test
    fun `um item aplicado ao stock sai da lista e só se pode apagar`() = loggedInTest {
        val list = createList(fields { put("name", "Continente") }).id
        val milk = createProduct(ProductInput("Leite meio-gordo", dimension = "volume", displayUnitId = unitId("l"))).product.id
        val item = createItem(fields { put("listId", list); put("productId", milk); put("qty", "1000"); put("inCart", true) })
        val note = createItem(fields { put("listId", list); put("freeText", "pilhas"); put("inCart", true) })

        val applied = post("/shopping-lists/apply", ApplyInput(listOf(ItemVersion(item.id, item.version), ItemVersion(note.id, note.version))))
        assertEquals(HttpStatusCode.Created, applied.status, applied.bodyAsText())
        // O texto livre também sai, sem lote
        assertEquals(emptyList<ShoppingListItemDto>(), items())
        assertEquals(2, get("/shopping-list-items?includeApplied=true").body<List<ShoppingListItemDto>>().size)

        assertError(HttpStatusCode.Conflict, "item_applied", updateItemResponse(item.id, fields { put("inCart", false) }))
        assertError(HttpStatusCode.Conflict, "item_applied", updateItemResponse(note.id, fields { put("productId", milk) }))
        assertEquals(HttpStatusCode.NoContent, delete("/shopping-list-items/${item.id}").status)
    }

    @Test
    fun `editar um item automático passa-o a manual, riscar não`() = loggedInTest {
        val list = createList(fields { put("name", "Continente") }).id
        val milk = createProduct(ProductInput("Leite meio-gordo", dimension = "volume", displayUnitId = unitId("l"))).product.id
        db.sql("INSERT INTO shopping_list_item (id, list_id, product_id, qty, source) VALUES ('$ITEM', '$list', '$milk', 2000, 'auto')")

        assertEquals("auto", updateItem(ITEM, fields { put("inCart", true) }).source)
        assertEquals("auto", updateItem(ITEM, fields { put("note", "o de pacote") }).source)
        assertEquals("manual", updateItem(ITEM, fields { put("qty", "3000") }).source)
    }

    @Test
    fun `um item do pai passa para a variedade lida, e a unidade converte pela do pai`() = loggedInTest {
        val list = createList(fields { put("name", "Continente") }).id
        val grams = unitId("g")
        val pieces = unitId("pc")
        val potato = createProduct(ProductInput("Batata", dimension = "mass", displayUnitId = grams)).product.id
        put("/products/$potato/units/$pieces", ProductUnitInput("1", "150"))
        val purple = createProduct(ProductInput("Batata roxa", parentId = potato, dimension = "mass", displayUnitId = grams)).product.id
        val bag = post("/products/$purple/barcodes", BarcodeInput("5601234000011", packQty = "1500")).body<BarcodeDto>().id
        db.sql("INSERT INTO shopping_list_item (id, list_id, product_id, qty, unit_id, source) VALUES ('$ITEM', '$list', '$potato', 450, '$pieces', 'auto')")

        // Na loja leu-se o saco da roxa: o conteúdo e o código vão na mesma alteração, como no telemóvel.
        // As 3 batatas continuam a converter, pela conversão do pai; e mudar o conteúdo passa o item a manual.
        val item = updateItem(ITEM, fields { put("productId", purple); put("barcodeId", bag); put("price", "1.99") })
        assertEquals(Triple(purple, pieces, bag), Triple(item.productId, item.unitId, item.barcodeId))
        assertEquals("manual", item.source)
    }

    @Test
    fun `a web ganha a tudo o que o item já tem, mesmo vindo de um relógio adiantado`() = loggedInTest {
        val list = createList(fields { put("name", "Continente") }).id
        val item = createItem(fields { put("listId", list); put("freeText", "pão") })

        val ahead = Hlc(TODAY.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(), 0, "telemovel")
        val op = SyncOp(UUID.randomUUID().toString(), "shopping_list_item", item.id, ahead.toString(), fields = fields { put("note", "do telemóvel") })
        assertEquals(HttpStatusCode.OK, client.post("/sync/push") { bearer(token); json(PushInput(listOf(op))) }.status)

        val edited = updateItem(item.id, fields { put("note", "da web") })
        assertEquals("da web", edited.note)
        val stamp = Hlc.parse(edited.fieldClock.getValue("note"))
        assertEquals(ahead.millis to 1, stamp.millis to stamp.counter)
    }

    @Test
    fun `a lista de compras exige autenticação`() = apiTest {
        firstUserToken()
        for (path in listOf("/api/v1/shopping-lists", "/api/v1/shopping-list-items", "/sync")) {
            assertEquals(HttpStatusCode.Unauthorized, client.get(path).status, path)
        }
    }

    private companion object {
        const val ITEM = "01900000-0000-7000-8000-000000000060"
    }
}

/** Um objeto JSON com os campos que mudam: um campo em falta não é o mesmo que um campo a null. */
fun fields(block: JsonObjectBuilder.() -> Unit): JsonObject = buildJsonObject(block)

private suspend fun LoggedInApi.createList(changes: JsonObject): ShoppingListDto {
    val response = post("/shopping-lists", changes)
    assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
    return response.body()
}

suspend fun LoggedInApi.createItem(changes: JsonObject): ShoppingListItemDto {
    val response = post("/shopping-list-items", changes)
    assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
    return response.body()
}

private suspend fun LoggedInApi.updateItemResponse(id: String, changes: JsonObject): HttpResponse = patch("/shopping-list-items/$id", changes)

private suspend fun LoggedInApi.updateItem(id: String, changes: JsonObject): ShoppingListItemDto {
    val response = updateItemResponse(id, changes)
    assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
    return response.body()
}

private suspend fun LoggedInApi.items() = get("/shopping-list-items").body<List<ShoppingListItemDto>>()

private suspend fun LoggedInApi.me(token: String) = client.get("/api/v1/auth/me") { bearer(token) }

