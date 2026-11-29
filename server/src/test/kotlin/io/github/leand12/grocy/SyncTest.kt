package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.shopping.ShoppingListItemDto
import io.github.leand12.grocy.stock.ApplyInput
import io.github.leand12.grocy.stock.ItemVersion
import io.github.leand12.grocy.sync.DeletedDto
import io.github.leand12.grocy.sync.Hlc
import io.github.leand12.grocy.sync.PushInput
import io.github.leand12.grocy.sync.PushResultDto
import io.github.leand12.grocy.sync.SyncChangesDto
import io.github.leand12.grocy.sync.SyncOp
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

class SyncTest {

    @Test
    fun `o push cria listas e itens offline, e um reenvio não repete nada`() = loggedInTest {
        val ops = listOf(
            op("shopping_list", LIST, at(1), fields { put("name", "Lidl") }),
            op("shopping_list_item", BREAD, at(2), fields { put("listId", LIST); put("freeText", "pão"); put("inCart", true) }),
        )
        assertEquals(PushResultDto(emptyList()), push(ops))
        val item = items().single()
        assertEquals(Triple(LIST, "pão", true), Triple(item.listId, item.freeText, item.inCart))
        // Riscado quando se riscou no telemóvel, e não quando chegou ao servidor
        assertEquals(at(2).toString(), item.fieldClock["cart"])
        assertEquals(Instant.ofEpochMilli(at(2).millis), OffsetDateTime.parse(item.cartedAt).toInstant())

        // A rede caiu antes da resposta e o telemóvel envia outra vez: nada muda
        val version = item.version
        assertEquals(PushResultDto(emptyList()), push(ops))
        assertEquals(version, items().single().version)
    }

    @Test
    fun `a última alteração ganha, grupo a grupo`() = loggedInTest {
        push(listOf(op("shopping_list", LIST, at(1), fields { put("name", "Lidl") })))
        val milk = createProduct(ProductInput("Leite meio-gordo", dimension = "volume", displayUnitId = unitId("l"))).product.id
        push(listOf(op("shopping_list_item", BREAD, at(2), fields { put("listId", LIST); put("productId", milk); put("qty", "1000") })))

        // O tablet mudou a quantidade mais tarde; o telemóvel, que esteve offline, riscou e mudou a quantidade antes
        push(listOf(op("shopping_list_item", BREAD, at(5), fields { put("qty", "3000") })))
        push(listOf(op("shopping_list_item", BREAD, at(4), fields { put("qty", "2000"); put("inCart", true) })))
        val item = items().single()
        assertEquals("3000" to true, item.qty to item.inCart)
        assertEquals(mapOf("list" to at(2), "content" to at(2), "qty" to at(5), "cart" to at(4)).mapValues { it.value.toString() }, item.fieldClock)

        // Com a mesma hora, ganha o contador e depois o nó
        push(listOf(op("shopping_list_item", BREAD, Hlc(at(5).millis, 0, "z"), fields { put("note", "z") })))
        push(listOf(op("shopping_list_item", BREAD, Hlc(at(5).millis, 0, "a"), fields { put("note", "a") })))
        assertEquals("z", items().single().note)
    }

    @Test
    fun `remover ganha a editar`() = loggedInTest {
        push(listOf(op("shopping_list", LIST, at(1), fields { put("name", "Lidl") })))
        push(listOf(op("shopping_list_item", BREAD, at(2), fields { put("listId", LIST); put("freeText", "pão") })))

        // Apagado num telemóvel; o outro, offline, editou depois
        push(listOf(delete("shopping_list_item", BREAD, at(3))))
        assertEquals(PushResultDto(emptyList()), push(listOf(op("shopping_list_item", BREAD, at(9), fields { put("note", "do forno") }))))
        val recreate = op("shopping_list_item", BREAD, at(9), fields { put("listId", LIST); put("freeText", "pão") })
        assertEquals(PushResultDto(emptyList()), push(listOf(recreate)))
        assertEquals(emptyList<ShoppingListItemDto>(), items())

        // Apagar uma lista apaga os itens dela, e um item novo nessa lista é recusado
        push(listOf(op("shopping_list_item", EGGS, at(10), fields { put("listId", LIST); put("freeText", "ovos") })))
        push(listOf(delete("shopping_list", LIST, at(11))))
        val late = op("shopping_list_item", MILK, at(12), fields { put("listId", LIST); put("freeText", "leite") })
        assertEquals(listOf(late.opId to "invalid_reference"), push(listOf(late)).rejected.map { it.opId to it.code })
        assertEquals(
            setOf(DeletedDto("shopping_list_item", BREAD), DeletedDto("shopping_list_item", EGGS), DeletedDto("shopping_list", LIST)),
            pull(1).deleted.toSet(),
        )
    }

    @Test
    fun `as ops inválidas são recusadas sem bloquear as outras`() = loggedInTest {
        val good = op("shopping_list", LIST, at(1), fields { put("name", "Lidl") })
        val noList = op("shopping_list_item", BREAD, at(2), fields { put("listId", UUID.randomUUID().toString()); put("freeText", "pão") })
        val badQty = op("shopping_list_item", EGGS, at(2), fields { put("listId", LIST); put("freeText", "ovos"); put("qty", "0") })
        val badHlc = op("shopping_list_item", MILK, at(2), fields { put("listId", LIST); put("freeText", "leite") }).copy(hlc = "ontem")
        val badEntity = op("stock_lot", MILK, at(2), fields { put("qty", "1") })
        val good2 = op("shopping_list_item", MILK, at(3), fields { put("listId", LIST); put("freeText", "leite") })
        val ops = listOf(good, noList, badQty, badHlc, badEntity, good2)

        val result = push(ops)
        assertEquals(
            listOf(noList.opId to "invalid_reference", badQty.opId to "invalid_quantity", badHlc.opId to "invalid_hlc", badEntity.opId to "invalid_entity"),
            result.rejected.map { it.opId to it.code },
        )
        assertEquals(listOf("leite"), items().map { it.freeText })

        // Já foram tratadas: não voltam a ser recusadas nem aplicadas
        assertEquals(PushResultDto(emptyList()), push(ops))
        assertEquals(6L, db.long("SELECT count(*) FROM applied_op"))

        assertError(HttpStatusCode.BadRequest, "too_many_ops", pushResponse(List(501) { good2.copy(opId = UUID.randomUUID().toString()) }))
    }

    @Test
    fun `um item aplicado ao stock ignora as edições de quem ainda não sabia`() = loggedInTest {
        push(listOf(op("shopping_list", LIST, at(1), fields { put("name", "Lidl") })))
        val milk = createProduct(ProductInput("Leite meio-gordo", dimension = "volume", displayUnitId = unitId("l"))).product.id
        push(listOf(op("shopping_list_item", MILK, at(2), fields { put("listId", LIST); put("productId", milk); put("qty", "1000"); put("inCart", true) })))
        val item = items().single()
        assertEquals(HttpStatusCode.Created, post("/shopping-lists/apply", ApplyInput(listOf(ItemVersion(item.id, item.version)))).status)
        val applied = get("/shopping-list-items?includeApplied=true").body<List<ShoppingListItemDto>>().single()

        assertEquals(PushResultDto(emptyList()), push(listOf(op("shopping_list_item", MILK, at(9), fields { put("inCart", false) }))))
        assertEquals(applied, get("/shopping-list-items?includeApplied=true").body<List<ShoppingListItemDto>>().single())
    }

    @Test
    fun `o pull traz o que mudou desde o cursor`() = loggedInTest {
        val milk = createProduct(ProductInput("Leite meio-gordo", dimension = "volume", displayUnitId = unitId("l"))).product.id
        push(
            listOf(
                op("shopping_list", LIST, at(1), fields { put("name", "Lidl") }),
                op("shopping_list_item", MILK, at(2), fields { put("listId", LIST); put("productId", milk) }),
                op("shopping_list_item", BREAD, at(2), fields { put("listId", LIST); put("freeText", "pão") }),
            ),
        )

        // Do zero vem tudo, incluindo o catálogo e os utilizadores
        val first = pull(0)
        assertTrue(first.full)
        assertEquals(11, first.units.size)
        assertEquals(listOf("leandro"), first.users.map { it.username })
        assertEquals(listOf(milk), first.products.map { it.id })
        assertEquals(listOf(LIST), first.shoppingLists.map { it.id })
        assertEquals(setOf(MILK, BREAD), first.shoppingListItems.map { it.id }.toSet())
        assertEquals(emptyList<DeletedDto>(), first.deleted)

        // Depois, só o que mudou
        push(listOf(op("shopping_list_item", MILK, at(3), fields { put("qty", "2000") }), delete("shopping_list_item", BREAD, at(3))))
        val next = pull(first.head)
        assertEquals(false to first.head + 1, next.full to next.head)
        assertEquals(listOf(MILK to "2000"), next.shoppingListItems.map { it.id to it.qty })
        assertEquals(listOf(DeletedDto("shopping_list_item", BREAD)), next.deleted)
        assertEquals(listOf(0, 0, 0), listOf(next.units.size, next.products.size, next.shoppingLists.size))

        // Nada de novo; e um cursor à frente do servidor recomeça do zero
        assertEquals(next.copy(shoppingListItems = emptyList(), deleted = emptyList()), pull(next.head))
        assertTrue(pull(next.head + 100).full)
        assertError(HttpStatusCode.BadRequest, "invalid_value", client.get("/sync?since=ontem") { bearer(token) })
    }

    @Test
    fun `o pull nunca mostra uma transação por confirmar`() = loggedInTest {
        val before = pull(0)
        db.connection.use { connection ->
            connection.autoCommit = false
            connection.createStatement().use { it.execute("INSERT INTO store (name) VALUES ('Lidl')") }

            val during = pull(before.head)
            assertEquals(before.head to 0, during.head to during.stores.size)

            connection.commit()
        }
        val after = pull(before.head)
        assertEquals(before.head + 1 to listOf("Lidl"), after.head to after.stores.map { it.name })
    }

    private companion object {
        const val LIST = "01900000-0000-7000-8000-000000000050"
        const val BREAD = "01900000-0000-7000-8000-000000000051"
        const val EGGS = "01900000-0000-7000-8000-000000000052"
        const val MILK = "01900000-0000-7000-8000-000000000053"

        /** Um carimbo do telemóvel, [minutes] minutos depois das 10h de hoje. */
        fun at(minutes: Int) = Hlc(TODAY.atTime(10, minutes).toInstant(ZoneOffset.UTC).toEpochMilli(), 0, "telemovel")

        fun op(entity: String, id: String, hlc: Hlc, fields: JsonObject) = SyncOp(UUID.randomUUID().toString(), entity, id, hlc.toString(), fields = fields)

        fun delete(entity: String, id: String, hlc: Hlc) = SyncOp(UUID.randomUUID().toString(), entity, id, hlc.toString(), delete = true)
    }
}

private suspend fun LoggedInApi.pushResponse(ops: List<SyncOp>): HttpResponse = client.post("/sync/push") { bearer(token); json(PushInput(ops)) }

private suspend fun LoggedInApi.push(ops: List<SyncOp>): PushResultDto {
    val response = pushResponse(ops)
    assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
    return response.body()
}

private suspend fun LoggedInApi.pull(since: Long): SyncChangesDto {
    val response = client.get("/sync?since=$since") { bearer(token) }
    assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
    return response.body()
}

private suspend fun LoggedInApi.items() = get("/shopping-list-items").body<List<ShoppingListItemDto>>()
