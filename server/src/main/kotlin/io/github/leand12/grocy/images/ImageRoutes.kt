package io.github.leand12.grocy.images

import io.github.leand12.grocy.uuidParameter
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.header
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray

/** Para enviar, o corpo do PUT é o próprio ficheiro; o tipo vem dos bytes, e não do Content-Type. */
fun Route.imageRoutes(images: ImageService) {
    // Uma imagem nunca muda: o mesmo id é sempre o mesmo ficheiro, por isso pode ficar em cache para sempre.
    get("/images/{id}") {
        val image = images.get(call.uuidParameter("id"))
        val etag = "\"${image.sha256}\""
        call.response.header(HttpHeaders.ETag, etag)
        call.response.header(HttpHeaders.CacheControl, "private, max-age=31536000, immutable")
        if (call.request.header(HttpHeaders.IfNoneMatch) == etag) {
            call.respond(HttpStatusCode.NotModified)
        } else {
            call.respondBytes(image.bytes, ContentType.parse(image.contentType))
        }
    }

    route("/products/{id}/image") {
        put { call.respond(images.setProductImage(call.uuidParameter("id"), call.receiveImage())) }
        delete {
            images.removeProductImage(call.uuidParameter("id"))
            call.respond(HttpStatusCode.NoContent)
        }
    }
    route("/products/{id}/barcodes/{barcodeId}/image") {
        put { call.respond(images.setBarcodeImage(call.uuidParameter("id"), call.uuidParameter("barcodeId"), call.receiveImage())) }
        delete {
            images.removeBarcodeImage(call.uuidParameter("id"), call.uuidParameter("barcodeId"))
            call.respond(HttpStatusCode.NoContent)
        }
    }
    route("/recipes/{id}/image") {
        put { call.respond(images.setRecipeImage(call.uuidParameter("id"), call.receiveImage())) }
        delete {
            images.removeRecipeImage(call.uuidParameter("id"))
            call.respond(HttpStatusCode.NoContent)
        }
    }
}

/** Lê o corpo até um byte a mais do que o limite: chega para saber que passou, sem ler um ficheiro enorme. */
private suspend fun ApplicationCall.receiveImage(): ByteArray =
    receiveChannel().readRemaining(ImageService.MAX_BYTES + 1L).readByteArray()
