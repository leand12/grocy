package io.github.leand12.grocy

import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.httpMethod
import io.ktor.server.response.respond
import kotlinx.serialization.Serializable
import org.jooq.exception.DataAccessException

/** Erro esperado, devolvido como [ApiError]. O cliente traduz pelo [code]; a mensagem é para quem depura. */
class ApiException(val status: HttpStatusCode, val code: String, override val message: String) : RuntimeException(message)

@Serializable
data class ApiError(val code: String, val message: String)

fun notFound(code: String, message: String) = ApiException(HttpStatusCode.NotFound, code, message)

fun Application.installErrorHandling() {
    install(StatusPages) {
        exception<ApiException> { call, cause -> call.respond(cause.status, ApiError(cause.code, cause.message)) }
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError("bad_request", "Pedido mal formado"))
        }
        // Restrições da base que o serviço não verificou antes; os casos com mensagem própria tratam-se no serviço.
        exception<DataAccessException> { call, cause ->
            val error = cause.toApiException(deleting = call.request.httpMethod == HttpMethod.Delete) ?: throw cause
            call.respond(error.status, ApiError(error.code, error.message))
        }
    }
}

private fun DataAccessException.toApiException(deleting: Boolean): ApiException? = when (sqlState()) {
    "23505" -> ApiException(HttpStatusCode.Conflict, "duplicate", "Já existe um registo com esse valor")
    "23503" ->
        if (deleting) ApiException(HttpStatusCode.Conflict, "in_use", "Está em uso e não pode ser apagado")
        else ApiException(HttpStatusCode.BadRequest, "invalid_reference", "Referência a um registo que não existe")
    "23514" -> ApiException(HttpStatusCode.BadRequest, "invalid_value", "Valor recusado pela base de dados")
    else -> null
}
