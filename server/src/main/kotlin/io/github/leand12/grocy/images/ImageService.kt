package io.github.leand12.grocy.images

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.tables.records.ImageRecord
import io.github.leand12.grocy.db.tables.references.IMAGE
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.db.tables.references.PRODUCT_BARCODE
import io.github.leand12.grocy.db.tables.references.RECIPE
import io.github.leand12.grocy.io
import io.github.leand12.grocy.joinWriteQueue
import io.github.leand12.grocy.notFound
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.Serializable
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import java.security.MessageDigest
import java.util.HexFormat
import java.util.UUID

@Serializable
data class ImageDto(val id: String, val contentType: String, val byteSize: Int, val width: Int, val height: Int)

/** Uma imagem com o ficheiro. */
class StoredImage(val contentType: String, val sha256: String, val bytes: ByteArray)

/**
 * As imagens dos produtos (sem código, como a fruta), das embalagens e das receitas. Os ficheiros
 * ficam no [store]; um ficheiro igual a outro já guardado usa a mesma imagem. As regras estão em
 * docs/imagens.md.
 */
class ImageService(private val db: DSLContext, private val store: ImageStore) {

    suspend fun get(id: UUID): StoredImage = db.io { ctx ->
        val image = ctx.fetchOne(IMAGE, IMAGE.ID.eq(id)) ?: throw imageNotFound()
        val bytes = store.read(id) ?: throw imageNotFound()
        StoredImage(image.contentType, HexFormat.of().formatHex(image.sha256), bytes)
    }

    suspend fun setProductImage(productId: UUID, bytes: ByteArray): ImageDto =
        attach(bytes, notFound("product_not_found", "Produto não encontrado")) { tx, imageId ->
            tx.update(PRODUCT).set(PRODUCT.IMAGE_ID, imageId).where(PRODUCT.ID.eq(productId)).execute()
        }

    suspend fun removeProductImage(productId: UUID) {
        val updated = db.io { it.update(PRODUCT).set(PRODUCT.IMAGE_ID, noImage).where(PRODUCT.ID.eq(productId)).execute() }
        if (updated == 0) throw notFound("product_not_found", "Produto não encontrado")
    }

    suspend fun setBarcodeImage(productId: UUID, barcodeId: UUID, bytes: ByteArray): ImageDto =
        attach(bytes, notFound("barcode_not_found", "Código de barras não encontrado")) { tx, imageId ->
            tx.update(PRODUCT_BARCODE).set(PRODUCT_BARCODE.IMAGE_ID, imageId)
                .where(PRODUCT_BARCODE.ID.eq(barcodeId), PRODUCT_BARCODE.PRODUCT_ID.eq(productId))
                .execute()
        }

    suspend fun removeBarcodeImage(productId: UUID, barcodeId: UUID) {
        val updated = db.io {
            it.update(PRODUCT_BARCODE).set(PRODUCT_BARCODE.IMAGE_ID, noImage)
                .where(PRODUCT_BARCODE.ID.eq(barcodeId), PRODUCT_BARCODE.PRODUCT_ID.eq(productId))
                .execute()
        }
        if (updated == 0) throw notFound("barcode_not_found", "Código de barras não encontrado")
    }

    suspend fun setRecipeImage(recipeId: UUID, bytes: ByteArray): ImageDto =
        attach(bytes, notFound("recipe_not_found", "Receita não encontrada")) { tx, imageId ->
            tx.update(RECIPE).set(RECIPE.IMAGE_ID, imageId).where(RECIPE.ID.eq(recipeId)).execute()
        }

    suspend fun removeRecipeImage(recipeId: UUID) {
        val updated = db.io { it.update(RECIPE).set(RECIPE.IMAGE_ID, noImage).where(RECIPE.ID.eq(recipeId)).execute() }
        if (updated == 0) throw notFound("recipe_not_found", "Receita não encontrada")
    }

    /**
     * Guarda a imagem (ou reutiliza a que tem o mesmo conteúdo) e associa-a com [link], que devolve
     * quantas linhas mudou. Entra primeiro na fila de escrita, como a limpeza: assim, a limpeza nunca
     * apaga uma imagem que está a ser associada, nem um ficheiro escrito antes do commit.
     */
    private suspend fun attach(bytes: ByteArray, notFound: ApiException, link: (DSLContext, UUID) -> Int): ImageDto {
        val info = validate(bytes)
        val sha256 = MessageDigest.getInstance("SHA-256").digest(bytes)
        return db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                tx.joinWriteQueue()
                val existing = tx.fetchOne(IMAGE, IMAGE.SHA256.eq(sha256))
                val image = existing ?: tx.insertInto(IMAGE)
                    .set(IMAGE.CONTENT_TYPE, info.contentType)
                    .set(IMAGE.BYTE_SIZE, bytes.size)
                    .set(IMAGE.WIDTH, info.width)
                    .set(IMAGE.HEIGHT, info.height)
                    .set(IMAGE.SHA256, sha256)
                    .returning()
                    .fetchSingle()
                if (link(tx, image.id!!) == 0) throw notFound
                // Por último, para um pedido recusado não deixar o ficheiro para trás. Se o commit falhar
                // depois disto, o ficheiro fica sem linha na base e a limpeza apaga-o.
                if (existing == null) store.write(image.id!!, bytes)
                image.toDto()
            }
        }
    }

    private fun imageNotFound() = notFound("image_not_found", "Imagem não encontrada")

    companion object {
        /** Até 2 MB e 4096 px de lado: as apps reduzem as fotografias antes de as enviar. */
        const val MAX_BYTES = 2 * 1024 * 1024
        const val MAX_SIDE = 4096
    }
}

private val noImage = DSL.castNull(SQLDataType.UUID)

private fun validate(bytes: ByteArray): ImageInfo {
    if (bytes.size > ImageService.MAX_BYTES) {
        throw ApiException(HttpStatusCode.BadRequest, "image_too_large", "A imagem tem mais de 2 MB: reduz antes de enviar")
    }
    val info = detectImage(bytes)
        ?: throw ApiException(HttpStatusCode.BadRequest, "unsupported_image", "A imagem tem de ser JPEG, PNG ou WebP")
    if (info.width > ImageService.MAX_SIDE || info.height > ImageService.MAX_SIDE) {
        throw ApiException(HttpStatusCode.BadRequest, "image_too_large", "A imagem tem mais de ${ImageService.MAX_SIDE} px de lado: reduz antes de enviar")
    }
    return info
}

private fun ImageRecord.toDto() = ImageDto(id!!.toString(), contentType, byteSize, width, height)
