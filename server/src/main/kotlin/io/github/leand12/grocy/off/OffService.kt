package io.github.leand12.grocy.off

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.catalog.normalizeBarcode
import io.github.leand12.grocy.db.tables.references.PRODUCT_BARCODE
import io.github.leand12.grocy.images.ImageDto
import io.github.leand12.grocy.images.ImageService
import io.github.leand12.grocy.io
import io.github.leand12.grocy.notFound
import io.github.leand12.grocy.uuidParameter
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.jooq.DSLContext
import java.util.UUID

/** Uma sugestão para um código que a casa ainda não conhece; `packQty` vem na unidade base de `dimension`. */
@Serializable
data class OffSuggestionDto(
    val code: String,
    val name: String?,
    val brand: String?,
    val quantity: String?,
    val dimension: String?,
    val packQty: String?,
    val imageUrl: String?,
)

/**
 * Sugestões do Open Food Facts para códigos desconhecidos (docs/open-food-facts.md). Não cria nada
 * sozinho: é o utilizador que escolhe o produto genérico. Com [off] a null, está desligado.
 */
class OffService(private val off: OpenFoodFacts?, private val db: DSLContext, private val images: ImageService) {

    suspend fun lookup(code: String): OffSuggestionDto {
        val clean = normalizeBarcode(code)
        val product = fetch { it.product(clean) } ?: throw productNotFound()
        return OffSuggestionDto(product.code, product.name, product.brand, product.quantity, product.dimension, product.packQty?.toString(), product.imageUrl)
    }

    /** Descarrega a imagem da embalagem e associa-a ao código, com as regras das outras imagens. */
    suspend fun importImage(productId: UUID, barcodeId: UUID): ImageDto {
        val code = db.io {
            it.select(PRODUCT_BARCODE.CODE).from(PRODUCT_BARCODE)
                .where(PRODUCT_BARCODE.ID.eq(barcodeId), PRODUCT_BARCODE.PRODUCT_ID.eq(productId))
                .fetchOne()?.value1()
        } ?: throw notFound("barcode_not_found", "Código de barras não encontrado")
        val product = fetch { it.product(code) } ?: throw productNotFound()
        val url = product.imageUrl ?: throw notFound("off_image_not_found", "O Open Food Facts não tem imagem deste código")
        val bytes = fetch { it.image(url) }
        return images.setBarcodeImage(productId, barcodeId, bytes)
    }

    /** Um pedido ao Open Food Facts, fora das threads do Ktor; se não responder, 502. */
    private suspend fun <T> fetch(block: (OpenFoodFacts) -> T): T {
        val client = off ?: throw notFound("open_food_facts_disabled", "O Open Food Facts está desligado nesta casa")
        return try {
            withContext(Dispatchers.IO) { block(client) }
        } catch (e: OffUnavailableException) {
            throw ApiException(HttpStatusCode.BadGateway, "open_food_facts_unavailable", e.message ?: "O Open Food Facts não respondeu")
        }
    }

    private fun productNotFound() = notFound("off_product_not_found", "O Open Food Facts não conhece este código")
}

fun Route.offRoutes(off: OffService) {
    get("/barcodes/{code}/open-food-facts") { call.respond(off.lookup(call.parameters["code"]!!)) }
    post("/products/{id}/barcodes/{barcodeId}/image/open-food-facts") {
        call.respond(off.importImage(call.uuidParameter("id"), call.uuidParameter("barcodeId")))
    }
}
