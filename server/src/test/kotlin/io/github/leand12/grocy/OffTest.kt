package io.github.leand12.grocy

import com.sun.net.httpserver.HttpHandler
import com.sun.net.httpserver.HttpServer
import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.ProductDetailDto
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.images.ImageDto
import io.github.leand12.grocy.off.HttpOpenFoodFacts
import io.github.leand12.grocy.off.OffProduct
import io.github.leand12.grocy.off.OffSuggestionDto
import io.github.leand12.grocy.off.OffUnavailableException
import io.github.leand12.grocy.off.OpenFoodFacts
import io.github.leand12.grocy.off.parseProduct
import io.github.leand12.grocy.units.Quantity
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.InetSocketAddress
import java.net.URI
import java.time.Duration
import java.util.concurrent.Executors

class OffTest {

    @Test
    fun `lê o nome, a marca, a embalagem e a imagem da resposta da API`() {
        val body = """
            {"status": 1, "product": {"product_name": "Semi-skimmed milk", "product_name_pt": "Leite meio-gordo",
             "brands": "Mimosa, Lactogal", "quantity": "1 l", "product_quantity": "1000", "product_quantity_unit": "ml",
             "image_front_url": "https://images.openfoodfacts.org/images/products/560/123/400/0001/front_pt.jpg"}}
        """
        assertEquals(
            OffProduct("5601234000001", "Leite meio-gordo", "Mimosa", "1 l", "volume", Quantity.parse("1000"), MILK_IMAGE),
            parseProduct("5601234000001", body),
        )
        // Um número em JSON lê-se como texto decimal; uma unidade que não é base não dá embalagem
        val rice = parseProduct("1", """{"status": 1, "product": {"product_name": "Arroz", "product_quantity": 500.5, "product_quantity_unit": "g"}}""")
        assertEquals("mass" to Quantity.parse("500.5"), rice!!.dimension to rice.packQty)
        val eggs = parseProduct("2", """{"status": 1, "product": {"product_name": "Ovos", "product_quantity": 6, "product_quantity_unit": "un"}}""")
        assertEquals(null to null, eggs!!.dimension to eggs.packQty)
        // Sem nome em português, vale o inglês; sem nenhum dos dois, o da língua principal
        val honey = parseProduct("5", """{"status": 1, "product": {"product_name": "Miel", "product_name_en": "Honey", "product_name_pt": ""}}""")
        assertEquals("Honey", honey!!.name)
        val chives = parseProduct("6", """{"status": 1, "product": {"product_name": "Schnittlauch"}}""")
        assertEquals("Schnittlauch", chives!!.name)
        assertNull(parseProduct("3", """{"status": 0, "status_verbose": "product not found"}"""))
        assertNull(parseProduct("4", "não é JSON"))
    }

    @Test
    fun `pede à API com o User-Agent da app`() {
        var userAgent: String? = null
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/v2/product/") { exchange ->
                userAgent = exchange.requestHeaders.getFirst("User-Agent")
                val known = exchange.requestURI.path.endsWith("/5601234000001.json")
                val reply = if (known) """{"status": 1, "product": {"product_name": "Leite"}}""" else """{"status": 0}"""
                val bytes = reply.toByteArray()
                exchange.sendResponseHeaders(if (known) 200 else 404, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            // Uma imagem que se descarregaria sem problemas, se o endereço fosse aceite
            createContext("/imagem.jpg") { exchange ->
                val bytes = encode("jpg", 4, 4)
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            start()
        }
        try {
            val off = HttpOpenFoodFacts("http://127.0.0.1:${server.address.port}")
            assertEquals("Leite", off.product("5601234000001")?.name)
            assertNull(off.product("0000000000000"))
            assertEquals(true, userAgent?.startsWith("leand12-grocy/"))
            // As imagens só se descarregam do Open Food Facts, por HTTPS
            assertThrows<OffUnavailableException> { off.image("http://127.0.0.1:${server.address.port}/imagem.jpg") }
            assertThrows<OffUnavailableException> { off.image("https://openfoodfacts.org.exemplo.com/imagem.jpg") }
        } finally {
            server.stop(0)
        }
        assertThrows<OffUnavailableException> { HttpOpenFoodFacts("http://127.0.0.1:${server.address.port}").product("1") }
    }

    @Test
    fun `um servidor que manda os cabeçalhos e deixa de enviar não pendura o pedido`() {
        // Promete 1000 bytes, manda 10 e pára, como já fez o servidor das imagens do Open Food Facts.
        val stall = HttpHandler { exchange ->
            exchange.sendResponseHeaders(200, 1000)
            exchange.responseBody.write(ByteArray(10))
            exchange.responseBody.flush()
            Thread.sleep(3_000)
        }
        val threads = Executors.newCachedThreadPool()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = threads
            createContext("/api/v2/product/", stall)
            createContext("/imagem.jpg", stall)
            start()
        }
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val off = HttpOpenFoodFacts(base, deadline = Duration.ofMillis(300))
            val started = System.nanoTime()
            assertThrows<OffUnavailableException> { off.product("5601234000001") }
            assertThrows<OffUnavailableException> { off.download(URI("$base/imagem.jpg"), 2_000) }
            // Os dois desistem no prazo, e não quando o servidor acaba de esperar
            assertTrue(Duration.ofNanos(System.nanoTime() - started) < Duration.ofSeconds(2))
        } finally {
            server.stop(0)
            threads.shutdownNow()
        }
    }

    @Test
    fun `uma imagem lê-se só até ao limite, e só com 200`() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/grande.jpg") { exchange ->
                val bytes = ByteArray(5_000) { 1 }
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            createContext("/pequena.jpg") { exchange ->
                val bytes = encode("jpg", 4, 4)
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            createContext("/falta.jpg") { exchange -> exchange.sendResponseHeaders(404, -1) }
            start()
        }
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val off = HttpOpenFoodFacts(base)
            // Um byte a mais do que o limite das imagens chega para a validação a recusar: não se lê o resto.
            assertEquals(1_001, off.download(URI("$base/grande.jpg"), 1_001).size)
            assertEquals(encode("jpg", 4, 4).toList(), off.download(URI("$base/pequena.jpg"), 1_001).toList())
            assertThrows<OffUnavailableException> { off.download(URI("$base/falta.jpg"), 1_001) }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `sugere um código desconhecido`() = loggedInTest(openFoodFacts = fake) {
        assertEquals(
            OffSuggestionDto("5601234000001", "Leite meio-gordo", "Mimosa", "1 l", "volume", "1000", MILK_IMAGE),
            get("/barcodes/5601234000001/open-food-facts").body<OffSuggestionDto>(),
        )
        assertError(HttpStatusCode.NotFound, "off_product_not_found", get("/barcodes/0000000000000/open-food-facts"))
        assertError(HttpStatusCode.BadRequest, "invalid_barcode", get("/barcodes/560%20123/open-food-facts"))
    }

    @Test
    fun `descarrega a imagem da embalagem e associa-a ao código`() = loggedInTest(openFoodFacts = fake) {
        val milk = createProduct(ProductInput("Leite meio-gordo", dimension = "volume", displayUnitId = unitId("l"))).product.id
        val mimosa = post("/products/$milk/barcodes", BarcodeInput("5601234000001", brand = "Mimosa", packQty = "1000")).body<BarcodeDto>().id
        val response = client.post("/api/v1/products/$milk/barcodes/$mimosa/image/open-food-facts") { bearer(token) }
        assertEquals(HttpStatusCode.OK, response.status)
        val image = response.body<ImageDto>()
        assertEquals("image/jpeg" to 40, image.contentType to image.width)
        assertEquals(image.id, get("/products/$milk").body<ProductDetailDto>().barcodes.single().imageId)

        // Sem imagem no Open Food Facts, ou com um código de outro produto
        val agros = post("/products/$milk/barcodes", BarcodeInput("5601234000002")).body<BarcodeDto>().id
        assertError(HttpStatusCode.NotFound, "off_image_not_found", client.post("/api/v1/products/$milk/barcodes/$agros/image/open-food-facts") { bearer(token) })
        val eggs = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id
        assertError(HttpStatusCode.NotFound, "barcode_not_found", client.post("/api/v1/products/$eggs/barcodes/$mimosa/image/open-food-facts") { bearer(token) })
    }

    @Test
    fun `desligado ou sem resposta`() {
        loggedInTest {
            assertError(HttpStatusCode.NotFound, "open_food_facts_disabled", get("/barcodes/5601234000001/open-food-facts"))
        }
        loggedInTest(openFoodFacts = Down) {
            assertError(HttpStatusCode.BadGateway, "open_food_facts_unavailable", get("/barcodes/5601234000001/open-food-facts"))
        }
    }

    private companion object {
        const val MILK_IMAGE = "https://images.openfoodfacts.org/images/products/560/123/400/0001/front_pt.jpg"

        /** O Open Food Facts conhece dois leites, e só tem imagem do primeiro. */
        val fake = object : OpenFoodFacts {
            private val products = listOf(
                OffProduct("5601234000001", "Leite meio-gordo", "Mimosa", "1 l", "volume", Quantity.parse("1000"), MILK_IMAGE),
                OffProduct("5601234000002", "Leite meio-gordo", "Agros", "1 l", "volume", Quantity.parse("1000"), null),
            ).associateBy { it.code }

            override fun product(code: String) = products[code]

            override fun image(url: String) = if (url == MILK_IMAGE) encode("jpg", 40, 30) else throw OffUnavailableException("sem imagem")
        }

        object Down : OpenFoodFacts {
            override fun product(code: String) = throw OffUnavailableException("O Open Food Facts não respondeu")

            override fun image(url: String) = throw OffUnavailableException("O Open Food Facts não respondeu")
        }
    }
}
