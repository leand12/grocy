package io.github.leand12.grocy

import io.github.leand12.grocy.units.Factor
import io.github.leand12.grocy.units.Quantity
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import org.jooq.EnumType
import java.util.UUID

fun ApplicationCall.uuidParameter(name: String): UUID =
    parameters[name]?.let(::uuidOrNull) ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_id", "Identificador inválido")

/** Para ids que vêm no corpo do pedido: [field] aparece na mensagem de erro. */
fun parseUuid(field: String, value: String): UUID =
    uuidOrNull(value) ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_id", "Identificador inválido em '$field'")

/** Enums do PostgreSQL gerados pelo jOOQ; no JSON vão pelo valor da base ("mass", "best_before"). */
inline fun <reified E> parseLiteral(field: String, value: String): E where E : Enum<E>, E : EnumType =
    enumValues<E>().firstOrNull { it.literal == value }
        ?: throw ApiException(
            HttpStatusCode.BadRequest,
            "invalid_value",
            "Valor inválido em '$field': '$value' (aceita ${enumValues<E>().joinToString { it.literal }})",
        )

/** Quantidade estritamente positiva, com até 3 casas decimais. */
fun parsePositiveQuantity(field: String, value: String): Quantity {
    val quantity = runCatching { Quantity.parse(value) }.getOrNull()
    if (quantity == null || quantity <= Quantity.ZERO) {
        throw ApiException(
            HttpStatusCode.BadRequest,
            "invalid_quantity",
            "Quantidade inválida em '$field': '$value' (positiva, até 3 casas decimais)",
        )
    }
    return quantity
}

fun parseFactor(field: String, value: String): Factor =
    runCatching { Factor.parse(value) }.getOrNull()
        ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "Fator inválido em '$field': '$value' (positivo, até 6 casas decimais)")

private fun uuidOrNull(value: String) = runCatching { UUID.fromString(value) }.getOrNull()
