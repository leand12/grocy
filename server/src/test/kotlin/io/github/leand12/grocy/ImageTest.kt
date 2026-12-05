package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.ProductDetailDto
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.images.ImageDto
import io.github.leand12.grocy.images.ImageInfo
import io.github.leand12.grocy.images.detectImage
import io.github.leand12.grocy.recipes.RecipeDto
import io.github.leand12.grocy.recipes.RecipeInput
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.imageio.ImageIO

class ImageTest {

    @Test
    fun `reconhece JPEG, PNG e WebP pelo cabeçalho`() {
        assertEquals(ImageInfo("image/png", 3, 2), detectImage(encode("png", 3, 2)))
        assertEquals(ImageInfo("image/jpeg", 40, 30), detectImage(encode("jpg", 40, 30)))
        assertEquals(ImageInfo("image/webp", 400, 300), detectImage(webp("VP8 ", lossy(400, 300))))
        assertEquals(ImageInfo("image/webp", 1000, 16), detectImage(webp("VP8L", lossless(1000, 16))))
        assertEquals(ImageInfo("image/webp", 5000, 70000), detectImage(webp("VP8X", extended(5000, 70000))))
        for (bytes in listOf(ByteArray(0), "não é uma imagem".toByteArray(), byteArrayOf(0xFF.toByte(), 0xD8.toByte()), webp("VP8L", ByteArray(10)))) {
            assertNull(detectImage(bytes))
        }
    }

    @Test
    fun `um produto, uma embalagem ou uma receita recebem uma imagem`() = loggedInTest {
        val product = createProduct(ProductInput("Maçã", dimension = "count", displayUnitId = unitId("pc"))).product.id
        val png = encode("png", 3, 2)
        val image = upload("/products/$product/image", png).also { assertEquals(HttpStatusCode.OK, it.status, it.bodyAsText()) }.body<ImageDto>()
        assertEquals(ImageDto(image.id, "image/png", png.size, 3, 2), image)
        assertEquals(image.id, get("/products/$product").body<ProductDetailDto>().product.imageId)

        // Servida tal como veio, com cache para sempre: o mesmo id é sempre o mesmo ficheiro
        val served = get("/images/${image.id}")
        assertArrayEquals(png, served.readRawBytes())
        assertEquals(ContentType.Image.PNG, served.contentType())
        assertEquals("private, max-age=31536000, immutable", served.headers[HttpHeaders.CacheControl])
        val etag = served.headers[HttpHeaders.ETag]!!
        assertEquals(HttpStatusCode.NotModified, client.get("/api/v1/images/${image.id}") { bearer(token); header(HttpHeaders.IfNoneMatch, etag) }.status)

        // O mesmo ficheiro numa embalagem usa a mesma imagem
        val code = post("/products/$product/barcodes", BarcodeInput("5600000000017")).body<BarcodeDto>().id
        assertEquals(image.id, upload("/products/$product/barcodes/$code/image", png).body<ImageDto>().id)
        assertEquals(1, images.ids().size)

        val recipe = post("/recipes", RecipeInput("Tarte de maçã")).body<RecipeDto>().id
        val jpeg = upload("/recipes/$recipe/image", encode("jpg", 40, 30)).body<ImageDto>()
        assertEquals("image/jpeg" to jpeg.id, "image/jpeg" to get("/recipes/$recipe").body<RecipeDto>().imageId)

        // Tirar a imagem ao produto não a apaga: a embalagem continua a usá-la
        assertEquals(HttpStatusCode.NoContent, delete("/products/$product/image").status)
        assertNull(get("/products/$product").body<ProductDetailDto>().product.imageId)
        assertEquals(HttpStatusCode.OK, get("/images/${image.id}").status)
        assertEquals(HttpStatusCode.NoContent, delete("/products/$product/barcodes/$code/image").status)
        assertEquals(HttpStatusCode.NoContent, delete("/recipes/$recipe/image").status)
    }

    @Test
    fun `recusa ficheiros grandes demais ou que não são imagens`() = loggedInTest {
        val product = createProduct(ProductInput("Maçã", dimension = "count", displayUnitId = unitId("pc"))).product.id
        assertError(HttpStatusCode.BadRequest, "image_too_large", upload("/products/$product/image", ByteArray(2 * 1024 * 1024 + 1)))
        assertError(HttpStatusCode.BadRequest, "image_too_large", upload("/products/$product/image", encode("png", 5000, 1)))
        assertError(HttpStatusCode.BadRequest, "unsupported_image", upload("/products/$product/image", "<svg/>".toByteArray()))
        assertError(HttpStatusCode.NotFound, "product_not_found", upload("/products/${UUID.randomUUID()}/image", encode("png", 3, 2)))
        val other = createProduct(ProductInput("Pera", dimension = "count", displayUnitId = unitId("pc"))).product.id
        val code = post("/products/$other/barcodes", BarcodeInput("5600000000024")).body<BarcodeDto>().id
        assertError(HttpStatusCode.NotFound, "barcode_not_found", upload("/products/$product/barcodes/$code/image", encode("png", 3, 2)))
        assertError(HttpStatusCode.NotFound, "image_not_found", get("/images/${UUID.randomUUID()}"))
        assertEquals(emptyList<UUID>(), images.ids())
    }

    @Test
    fun `as imagens exigem autenticação`() = apiTest {
        firstUserToken()
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/images/${UUID.randomUUID()}").status)
    }
}

/** O corpo é o próprio ficheiro; o Content-Type não interessa, porque o tipo vem dos bytes. */
suspend fun LoggedInApi.upload(path: String, bytes: ByteArray): HttpResponse =
    client.put("/api/v1$path") {
        bearer(token)
        contentType(ContentType.Application.OctetStream)
        setBody(bytes)
    }

/** Uma imagem preta, codificada pelo próprio Java. */
fun encode(format: String, width: Int, height: Int): ByteArray =
    ByteArrayOutputStream().also { ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, it) }.toByteArray()

// Cabeçalhos WebP mínimos: chegam para ler as dimensões, que é tudo o que o servidor faz.

private fun webp(chunk: String, payload: ByteArray): ByteArray =
    "RIFF".toByteArray() + le32(payload.size + 12) + "WEBP".toByteArray() + chunk.toByteArray() + le32(payload.size) + payload

private fun lossy(width: Int, height: Int) = byteArrayOf(0, 0, 0, 0x9D.toByte(), 0x01, 0x2A) + le16(width) + le16(height)

private fun lossless(width: Int, height: Int) = byteArrayOf(0x2F) + le32((width - 1) or ((height - 1) shl 14)) + ByteArray(5)

private fun extended(width: Int, height: Int) = ByteArray(4) + le24(width - 1) + le24(height - 1)

private fun le16(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte())

private fun le24(v: Int) = le16(v) + byteArrayOf((v shr 16).toByte())

private fun le32(v: Int) = le24(v) + byteArrayOf((v shr 24).toByte())
