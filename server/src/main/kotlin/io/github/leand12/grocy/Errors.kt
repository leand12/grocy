package io.github.leand12.grocy

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import kotlinx.serialization.Serializable

/** Erro esperado, devolvido como [ApiError]. O cliente traduz pelo [code]; a mensagem é para quem depura. */
class ApiException(val status: HttpStatusCode, val code: String, override val message: String) : RuntimeException(message)

@Serializable
data class ApiError(val code: String, val message: String)

fun Application.installErrorHandling() {
    install(StatusPages) {
        exception<ApiException> { call, cause -> call.respond(cause.status, ApiError(cause.code, cause.message)) }
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError("bad_request", "Pedido mal formado"))
        }
    }
}
