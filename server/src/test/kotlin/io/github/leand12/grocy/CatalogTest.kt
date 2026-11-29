package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.ArchivedRequest
import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.BarcodeLookupDto
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductDetailDto
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.catalog.ProductUnitDto
import io.github.leand12.grocy.catalog.ProductUnitInput
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.catalog.UnitInput
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class CatalogTest {

    @Test
    fun `categorias, localizações e lojas`() = catalogTest {
        for (path in listOf("/categories", "/locations", "/stores")) {
            val created = post(path, NamedItemInput("Laticínios", sortOrder = 2))
            assertEquals(HttpStatusCode.Created, created.status, path)
            val item = created.body<NamedItemDto>()

            assertError(HttpStatusCode.Conflict, "duplicate", post(path, NamedItemInput(" laticínios ")))
            assertError(HttpStatusCode.BadRequest, "invalid_name", post(path, NamedItemInput("   ")))
            assertEquals(NamedItemDto(item.id, "Lacticínios", 1), put("$path/${item.id}", NamedItemInput("Lacticínios", 1)).body<NamedItemDto>())
            assertEquals(listOf("Lacticínios"), get(path).body<List<NamedItemDto>>().map { it.name })

            assertEquals(HttpStatusCode.NoContent, delete("$path/${item.id}").status)
            assertEquals(HttpStatusCode.NotFound, delete("$path/${item.id}").status)
        }
    }

    @Test
    fun `apagar uma categoria deixa os produtos sem categoria`() = catalogTest {
        val category = post("/categories", NamedItemInput("Laticínios")).body<NamedItemDto>()
        val milk = createProduct(milk().copy(categoryId = category.id))
        assertEquals(category.id, milk.product.categoryId)

        delete("/categories/${category.id}")
        assertNull(get("/products/${milk.product.id}").body<ProductDetailDto>().product.categoryId)
    }

    @Test
    fun `criar produtos valida unidades, quantidades e modos`() = catalogTest {
        val milk = createProduct(milk())
        assertEquals("2000" to "quantity", milk.product.minStock to milk.product.stockMode)

        assertError(HttpStatusCode.BadRequest, "unit_not_convertible", post("/products", cream(displayUnitId = unitId("kg"))))
        assertError(HttpStatusCode.BadRequest, "invalid_value", post("/products", cream().copy(dimension = "peso")))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/products", cream().copy(minStock = "0.0001")))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/products", cream().copy(minStock = "-5")))
        assertError(HttpStatusCode.BadRequest, "invalid_min_stock", post("/products", cream().copy(stockMode = "presence", minStock = "1")))
        assertError(HttpStatusCode.BadRequest, "invalid_keep_in_stock", post("/products", cream().copy(keepInStock = true)))
        assertError(HttpStatusCode.BadRequest, "invalid_id", post("/products", cream().copy(categoryId = "não é um id")))
        assertError(HttpStatusCode.BadRequest, "invalid_reference", post("/products", cream().copy(categoryId = UUID.randomUUID().toString())))
        assertError(HttpStatusCode.Conflict, "duplicate", post("/products", milk().copy(name = "leite MEIO-GORDO")))

        val thyme = createProduct(
            ProductInput("Tomilho seco", dimension = "mass", stockMode = "presence", keepInStock = true, displayUnitId = unitId("g")),
        )
        assertTrue(thyme.product.keepInStock)
    }

    @Test
    fun `a dimensão só muda enquanto não há quantidades na unidade base`() = catalogTest {
        val id = createProduct(cream(dimension = "mass", displayUnitId = unitId("g"))).product.id
        assertEquals("volume", put("/products/$id", cream()).body<ProductDetailDto>().product.dimension)

        post("/products/$id/barcodes", BarcodeInput("5600000000017", packQty = "200"))
        assertError(
            HttpStatusCode.Conflict,
            "dimension_locked",
            put("/products/$id", cream(dimension = "mass", displayUnitId = unitId("g"))),
        )
    }

    @Test
    fun `o modo de stock só muda sem stock em casa`() = catalogTest {
        val id = createProduct(milk()).product.id
        db.sql("INSERT INTO stock_lot (product_id, stock_mode, qty) VALUES ('$id', 'quantity', 1000)")
        val byPresence = milk().copy(stockMode = "presence", minStock = null, keepInStock = true)
        assertError(HttpStatusCode.Conflict, "stock_mode_locked", put("/products/$id", byPresence))

        db.sql("UPDATE stock_lot SET qty = 0")
        assertEquals("presence", put("/products/$id", byPresence).body<ProductDetailDto>().product.stockMode)
    }

    @Test
    fun `códigos de barras de várias marcas`() = catalogTest {
        val id = createProduct(milk()).product.id
        val mimosa = post("/products/$id/barcodes", BarcodeInput("5601234000001", brand = "Mimosa", packQty = "1000"))
            .also { assertEquals(HttpStatusCode.Created, it.status) }.body<BarcodeDto>()
        val agros = post("/products/$id/barcodes", BarcodeInput(" 5601234000002 ", brand = "Agros", packQty = "1000")).body<BarcodeDto>()
        assertEquals(listOf("5601234000001", "5601234000002"), get("/products/$id").body<ProductDetailDto>().barcodes.map { it.code })

        // Um código só pode ser de um produto, e o erro diz de qual
        val eggs = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id
        val taken = post("/products/$eggs/barcodes", BarcodeInput("5601234000001"))
        assertError(HttpStatusCode.Conflict, "barcode_taken", taken)
        assertTrue("Leite meio-gordo" in taken.bodyAsText())
        assertError(HttpStatusCode.BadRequest, "invalid_barcode", post("/products/$id/barcodes", BarcodeInput("560 123")))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/products/$id/barcodes", BarcodeInput("5601234000003", packQty = "0")))

        val lookup = get("/barcodes/5601234000001").body<BarcodeLookupDto>()
        assertEquals("Leite meio-gordo" to "Mimosa", lookup.product.name to lookup.barcode.brand)
        assertError(HttpStatusCode.NotFound, "barcode_not_found", get("/barcodes/0000000"))

        // Favorito: só um código do próprio produto; apagá-lo deixa o produto sem favorito
        val withFavorite = put("/products/$id", milk().copy(favoriteBarcodeId = mimosa.id)).body<ProductDetailDto>()
        assertEquals(mimosa.id, withFavorite.product.favoriteBarcodeId)
        val eggCode = post("/products/$eggs/barcodes", BarcodeInput("5609999000006", packQty = "12")).body<BarcodeDto>()
        assertError(HttpStatusCode.BadRequest, "invalid_favorite_barcode", put("/products/$id", milk().copy(favoriteBarcodeId = eggCode.id)))
        assertEquals(HttpStatusCode.NoContent, delete("/products/$id/barcodes/${mimosa.id}").status)
        assertNull(get("/products/$id").body<ProductDetailDto>().product.favoriteBarcodeId)

        // Editar substitui tudo: a embalagem passa a pack de 6 e a marca fica vazia
        val edited = put("/products/$id/barcodes/${agros.id}", BarcodeInput("5601234000002", packQty = "6000")).body<BarcodeDto>()
        assertEquals("6000" to null, edited.packQty to edited.brand)
        assertError(HttpStatusCode.NotFound, "barcode_not_found", put("/products/$eggs/barcodes/${agros.id}", BarcodeInput("1")))
    }

    @Test
    fun `conversões de unidades do produto`() = catalogTest {
        val packet = post("/units", UnitInput("pacote", "pacotes")).body<UnitDto>()
        val id = createProduct(ProductInput("Esparguete", dimension = "mass", displayUnitId = unitId("g"))).product.id
        val inPackets = ProductInput("Esparguete", dimension = "mass", displayUnitId = packet.id)
        assertError(HttpStatusCode.BadRequest, "unit_not_convertible", put("/products/$id", inPackets))

        assertEquals(ProductUnitDto(packet.id, "1", "500"), put("/products/$id/units/${packet.id}", ProductUnitInput("1", "500")).body<ProductUnitDto>())
        assertEquals(packet.id, put("/products/$id", inPackets).body<ProductDetailDto>().product.displayUnitId)

        // Voltar a enviar substitui a conversão
        put("/products/$id/units/${packet.id}", ProductUnitInput("1", "1000"))
        assertEquals(listOf("1000"), get("/products/$id").body<ProductDetailDto>().units.map { it.baseQty })

        assertError(HttpStatusCode.BadRequest, "redundant_conversion", put("/products/$id/units/${unitId("kg")}", ProductUnitInput("1", "1000")))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", put("/products/$id/units/${packet.id}", ProductUnitInput("0", "500")))
        assertError(HttpStatusCode.Conflict, "unit_in_use", delete("/products/$id/units/${packet.id}"))
        assertError(HttpStatusCode.NotFound, "conversion_not_found", delete("/products/$id/units/${unitId("ml")}"))
    }

    @Test
    fun `uma conversão escrita noutra unidade da dimensão fica na unidade base`() = catalogTest {
        val flour = createProduct(ProductInput("Farinha", dimension = "mass", displayUnitId = unitId("g"))).product.id

        // "1 chávena = 120 g" fica "250 ml = 120 g" e passa a servir para colheres e ml
        val stored = put("/products/$flour/units/${unitId("cup")}", ProductUnitInput("1", "120")).body<ProductUnitDto>()
        assertEquals(ProductUnitDto(unitId("ml"), "250", "120"), stored)
        val inSpoons = ProductInput("Farinha", dimension = "mass", displayUnitId = unitId("tbsp"))
        assertEquals(unitId("tbsp"), put("/products/$flour", inSpoons).body<ProductDetailDto>().product.displayUnitId)

        // Outra unidade de volume substitui a mesma conversão: há só uma por dimensão
        put("/products/$flour/units/${unitId("tbsp")}", ProductUnitInput("1", "8"))
        assertEquals(listOf(ProductUnitDto(unitId("ml"), "15", "8")), get("/products/$flour").body<ProductDetailDto>().units)

        // Apagar pela chávena apaga a conversão de volume, desde que já não esteja em uso
        assertError(HttpStatusCode.Conflict, "unit_in_use", delete("/products/$flour/units/${unitId("cup")}"))
        put("/products/$flour", inSpoons.copy(displayUnitId = unitId("g")))
        assertEquals(HttpStatusCode.NoContent, delete("/products/$flour/units/${unitId("cup")}").status)
        assertEquals(emptyList<ProductUnitDto>(), get("/products/$flour").body<ProductDetailDto>().units)

        // Ovos: "0,06 kg = 1 ovo" fica "60 g = 1 ovo"
        val eggs = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id
        assertEquals(ProductUnitDto(unitId("g"), "60", "1"), put("/products/$eggs/units/${unitId("kg")}", ProductUnitInput("0.06", "1")).body<ProductUnitDto>())

        // Uma quantidade que arredonda a zero na base é recusada
        val tiny = post("/units", UnitInput("micrograma", dimension = "mass", toBase = "0.000001")).body<UnitDto>()
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", put("/products/$eggs/units/${tiny.id}", ProductUnitInput("0.001", "1")))
    }

    @Test
    fun `ovos ao quilo passam pela conversão para gramas`() = catalogTest {
        val id = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id
        val inKg = ProductInput("Ovos", dimension = "count", displayUnitId = unitId("kg"))
        assertError(HttpStatusCode.BadRequest, "unit_not_convertible", put("/products/$id", inKg))

        put("/products/$id/units/${unitId("g")}", ProductUnitInput("60", "1"))
        assertEquals(HttpStatusCode.OK, put("/products/$id", inKg).status)
        assertError(HttpStatusCode.Conflict, "unit_in_use", delete("/products/$id/units/${unitId("g")}"))

        // Também conta como uso uma quantidade escrita em gramas numa lista de compras
        put("/products/$id", inKg.copy(displayUnitId = unitId("pc")))
        db.sql("INSERT INTO shopping_list (id, name) VALUES ('$LIST', 'Continente')")
        db.sql("INSERT INTO shopping_list_item (list_id, product_id, qty, unit_id) VALUES ('$LIST', '$id', 6, '${unitId("g")}')")
        assertError(HttpStatusCode.Conflict, "unit_in_use", delete("/products/$id/units/${unitId("g")}"))
    }

    @Test
    fun `unidades da casa`() = catalogTest {
        val packet = post("/units", UnitInput("pacote", "pacotes")).also { assertEquals(HttpStatusCode.Created, it.status) }.body<UnitDto>()
        assertEquals(Triple(null, null, false), Triple(packet.dimension, packet.toBase, packet.isSystem))
        val ounce = post("/units", UnitInput("onça", dimension = "mass", toBase = "28.349523")).body<UnitDto>()
        assertEquals("28.349523", ounce.toBase)

        assertError(HttpStatusCode.BadRequest, "invalid_value", post("/units", UnitInput("libra", dimension = "mass")))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/units", UnitInput("libra", dimension = "mass", toBase = "453.5923701")))
        assertError(HttpStatusCode.Conflict, "duplicate", post("/units", UnitInput("Pacote")))
        assertError(HttpStatusCode.Forbidden, "system_unit", put("/units/${unitId("kg")}", UnitInput("quilo", dimension = "mass", toBase = "1000")))
        assertError(HttpStatusCode.Forbidden, "system_unit", delete("/units/${unitId("kg")}"))

        // Em uso, não se apaga nem muda de dimensão, mas pode mudar de nome
        val pasta = createProduct(ProductInput("Esparguete", dimension = "mass", displayUnitId = unitId("g"))).product.id
        put("/products/$pasta/units/${packet.id}", ProductUnitInput("1", "500"))
        assertError(HttpStatusCode.Conflict, "in_use", delete("/units/${packet.id}"))
        assertError(HttpStatusCode.Conflict, "unit_in_use", put("/units/${packet.id}", UnitInput("pacote", dimension = "count", toBase = "1")))
        assertEquals("embalagem", put("/units/${packet.id}", UnitInput("embalagem")).body<UnitDto>().name)
        assertEquals(HttpStatusCode.NoContent, delete("/units/${ounce.id}").status)
    }

    @Test
    fun `arquivar e apagar produtos`() = catalogTest {
        val milk = createProduct(milk()).product.id
        val eggs = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id

        assertTrue(put("/products/$eggs/archived", ArchivedRequest(true)).body<ProductDetailDto>().product.archived)
        assertEquals(listOf("Leite meio-gordo"), get("/products").body<List<ProductDto>>().map { it.name })
        assertEquals(listOf("Leite meio-gordo", "Ovos"), get("/products?includeArchived=true").body<List<ProductDto>>().map { it.name })
        assertFalse(put("/products/$eggs/archived", ArchivedRequest(false)).body<ProductDetailDto>().product.archived)

        // Com lotes, mesmo esgotados, só se arquiva
        db.sql("INSERT INTO stock_lot (product_id, stock_mode, qty) VALUES ('$milk', 'quantity', 0)")
        assertError(HttpStatusCode.Conflict, "product_in_use", delete("/products/$milk"))

        // Sem uso, apaga-se com os seus códigos
        post("/products/$eggs/barcodes", BarcodeInput("5609999000006"))
        assertEquals(HttpStatusCode.NoContent, delete("/products/$eggs").status)
        assertError(HttpStatusCode.NotFound, "barcode_not_found", get("/barcodes/5609999000006"))
        assertError(HttpStatusCode.NotFound, "product_not_found", get("/products/$eggs"))
    }

    @Test
    fun `o catálogo exige autenticação`() = apiTest {
        firstUserToken()
        for (path in listOf("/products", "/units", "/categories", "/locations", "/stores", "/barcodes/123")) {
            assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1$path").status, path)
        }
    }

    private companion object {
        const val LIST = "01900000-0000-7000-8000-000000000050"
    }
}

/** Testes do catálogo: já com um utilizador e um token, e caminhos relativos a /api/v1. */
private fun catalogTest(block: suspend CatalogApi.() -> Unit) = apiTest { CatalogApi(this, firstUserToken()).block() }

private class CatalogApi(api: ApiTest, val token: String) {
    val client = api.client
    val db = api.db

    suspend inline fun <reified T> post(path: String, body: T): HttpResponse = client.post("/api/v1$path") { bearer(token); json(body) }

    suspend inline fun <reified T> put(path: String, body: T): HttpResponse = client.put("/api/v1$path") { bearer(token); json(body) }

    suspend fun get(path: String): HttpResponse = client.get("/api/v1$path") { bearer(token) }

    suspend fun delete(path: String): HttpResponse = client.delete("/api/v1$path") { bearer(token) }

    suspend fun unitId(code: String): String = get("/units").body<List<UnitDto>>().single { it.code == code }.id

    suspend fun createProduct(input: ProductInput): ProductDetailDto {
        val response = post("/products", input)
        assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
        return response.body()
    }

    suspend fun milk() = ProductInput("Leite meio-gordo", dimension = "volume", displayUnitId = unitId("l"), minStock = "2000", defaultDueDays = 90)

    suspend fun cream(dimension: String = "volume", displayUnitId: String? = null) =
        ProductInput("Natas", dimension = dimension, displayUnitId = displayUnitId ?: unitId("ml"))
}
