package io.github.leand12.grocy

import io.github.leand12.grocy.auth.DeviceLoginRequest
import io.github.leand12.grocy.auth.DeviceLoginResponse
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.images.ImageDto
import io.github.leand12.grocy.shopping.ShoppingListDto
import io.github.leand12.grocy.shopping.ShoppingListItemDto
import io.github.leand12.grocy.stock.ApplyInput
import io.github.leand12.grocy.stock.ApplyResultDto
import io.github.leand12.grocy.stock.ItemVersion
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.sync.DeletedDto
import io.github.leand12.grocy.sync.Hlc
import io.github.leand12.grocy.sync.SyncOp
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.util.UUID

/** As datas dos registos são as da base; para envelhecer um registo, recua-se a data dele em SQL. */
class CleanupTest {

    @Test
    fun `apaga os itens aplicados há mais de 7 dias, e desfazer continua a repor os lotes`() = loggedInTest {
        val list = post("/shopping-lists", fields { put("name", "Continente") }).body<ShoppingListDto>().id
        val milk = createProduct(ProductInput("Leite meio-gordo", dimension = "volume", displayUnitId = unitId("l"))).product.id
        val oldItem = createItem(fields { put("listId", list); put("productId", milk); put("qty", "1000"); put("inCart", true) })
        val old = apply(oldItem)
        db.sql("UPDATE stock_batch SET created_at = created_at - interval '8 days' WHERE id = '${old.batch.id}'")
        val recent = createItem(fields { put("listId", list); put("productId", milk); put("qty", "2000"); put("inCart", true) })
        apply(recent)
        val pending = createItem(fields { put("listId", list); put("freeText", "pão") })

        assertEquals(1, cleanup().appliedItems)
        val left = get("/shopping-list-items?includeApplied=true").body<List<ShoppingListItemDto>>().map { it.id }
        assertEquals(setOf(recent.id, pending.id), left.toSet())
        assertEquals("shopping_list_item", db.value("SELECT entity FROM sync_tombstone WHERE entity_id = '${oldItem.id}'"))

        // Desfazer a compra antiga repõe o stock, mas o item já não volta à lista
        assertEquals(HttpStatusCode.OK, client.post("/api/v1/stock/batches/${old.batch.id}/undo") { bearer(token) }.status)
        assertEquals(listOf("2000"), get("/stock/lots?productId=$milk").body<List<LotDto>>().map { it.qty })
        assertEquals(setOf(recent.id, pending.id), get("/shopping-list-items?includeApplied=true").body<List<ShoppingListItemDto>>().map { it.id }.toSet())
    }

    @Test
    fun `apaga os tombstones antigos, e um cursor anterior a eles recomeça do zero`() = loggedInTest {
        val lidl = post("/stores", NamedItemInput("Lidl")).body<NamedItemDto>().id
        val aldi = post("/stores", NamedItemInput("Aldi")).body<NamedItemDto>().id
        val cursor = pull(0).head
        delete("/stores/$lidl")
        db.sql("UPDATE sync_tombstone SET deleted_at = deleted_at - interval '91 days' WHERE entity_id = '$lidl'")
        val purged = db.long("SELECT version FROM sync_tombstone WHERE entity_id = '$lidl'")
        delete("/stores/$aldi")

        assertEquals(1, cleanup().tombstones)
        assertEquals(purged, db.long("SELECT purged_version FROM sync_state"))

        // Quem não viu o apagamento da Lidl descarrega tudo; quem já o viu só recebe o resto
        assertTrue(pull(cursor).full)
        val next = pull(purged)
        assertEquals(false to listOf(DeletedDto("store", aldi)), next.full to next.deleted)
    }

    @Test
    fun `apaga as ops antigas e os tokens que já não servem`() = loggedInTest {
        val hlc = Hlc(System.currentTimeMillis(), 0, "telemovel").toString()
        val list = UUID.randomUUID().toString()
        push(listOf(SyncOp(OLD_OP, "shopping_list", list, hlc, fields = fields { put("name", "Lidl") })))
        db.sql("UPDATE applied_op SET applied_at = applied_at - interval '31 days' WHERE op_id = '$OLD_OP'")
        push(listOf(SyncOp(UUID.randomUUID().toString(), "shopping_list", list, hlc, fields = fields { put("sortOrder", 1) })))

        val revoked = login("Tablet")
        assertEquals(HttpStatusCode.NoContent, delete("/auth/tokens/${revoked.tokenId}").status)
        val expired = login("Telemóvel antigo")
        db.sql("UPDATE auth_token SET expires_at = now() - interval '1 day' WHERE id = '${expired.tokenId}'")

        assertEquals(CleanupReport(appliedItems = 0, tombstones = 0, appliedOps = 1, tokens = 2), cleanup())
        assertEquals(1L, db.long("SELECT count(*) FROM applied_op"))
        assertEquals(1L, db.long("SELECT count(*) FROM auth_token"))
        assertEquals(HttpStatusCode.OK, get("/auth/me").status)

        // Correr outra vez não apaga mais nada
        assertEquals(CleanupReport(0, 0, 0, 0), cleanup())
    }

    @Test
    fun `apaga as imagens que nada usa e os ficheiros sem linha na base`() = loggedInTest {
        val apple = createProduct(ProductInput("Maçã", dimension = "count", displayUnitId = unitId("pc"))).product.id
        val pear = createProduct(ProductInput("Pera", dimension = "count", displayUnitId = unitId("pc"))).product.id
        val used = upload("/products/$apple/image", encode("png", 3, 2)).body<ImageDto>().id
        val dropped = upload("/products/$pear/image", encode("png", 4, 2)).body<ImageDto>().id
        delete("/products/$pear/image")
        val orphan = UUID.randomUUID()
        images.write(orphan, byteArrayOf(1, 2, 3))

        assertEquals(CleanupReport(0, 0, 0, 0, images = 1, orphanFiles = 1), cleanup())
        assertEquals(listOf(UUID.fromString(used)), images.ids())
        assertEquals(HttpStatusCode.OK, get("/images/$used").status)
        assertEquals(HttpStatusCode.NotFound, get("/images/$dropped").status)
    }

    private companion object {
        const val OLD_OP = "01900000-0000-7000-8000-000000000090"
    }
}

private suspend fun LoggedInApi.cleanup() = CleanupService(Database.dsl(db), Clock.systemUTC(), images).run()

private suspend fun LoggedInApi.apply(item: ShoppingListItemDto): ApplyResultDto {
    val response = post("/shopping-lists/apply", ApplyInput(listOf(ItemVersion(item.id, item.version))))
    assertEquals(HttpStatusCode.Created, response.status)
    return response.body()
}

private suspend fun LoggedInApi.login(device: String): DeviceLoginResponse =
    client.post("/api/v1/auth/login") { json(DeviceLoginRequest("leandro", PASSWORD, device)) }.body()
