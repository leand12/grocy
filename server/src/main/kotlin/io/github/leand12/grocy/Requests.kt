package io.github.leand12.grocy

import io.github.leand12.grocy.money.Money
import io.github.leand12.grocy.units.Factor
import io.github.leand12.grocy.units.Quantity
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import org.jooq.EnumType
import java.time.LocalDate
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

/** Quantidade que pode ser zero, como o novo total ao acertar o inventário. */
fun parseNonNegativeQuantity(field: String, value: String): Quantity {
    val quantity = runCatching { Quantity.parse(value) }.getOrNull()
    if (quantity == null || quantity < Quantity.ZERO) {
        throw ApiException(
            HttpStatusCode.BadRequest,
            "invalid_quantity",
            "Quantidade inválida em '$field': '$value' (zero ou positiva, até 3 casas decimais)",
        )
    }
    return quantity
}

/** Porções de uma receita: positivas, com até 2 casas decimais, como `numeric(6,2)`. */
fun parseServings(field: String, value: String): Quantity {
    val servings = runCatching { Quantity.parse(value) }.getOrNull()
    if (servings == null || servings <= Quantity.ZERO || servings.milli % 10 != 0L || servings > MAX_SERVINGS) {
        throw ApiException(HttpStatusCode.BadRequest, "invalid_servings", "Porções inválidas em '$field': '$value' (positivas, até 2 casas decimais)")
    }
    return servings
}

private val MAX_SERVINGS = Quantity.parse("9999.99")

/** Preço em euros, zero ou positivo, com até 2 casas decimais. */
fun parseMoney(field: String, value: String): Money {
    val money = runCatching { Money.parse(value) }.getOrNull()
    if (money == null || money < Money.ZERO) {
        throw ApiException(HttpStatusCode.BadRequest, "invalid_price", "Preço inválido em '$field': '$value' (euros, até 2 casas decimais)")
    }
    return money
}

/** Data ISO 8601 sem hora: "2026-11-29". */
fun parseDate(field: String, value: String): LocalDate =
    runCatching { LocalDate.parse(value) }.getOrNull()
        ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_date", "Data inválida em '$field': '$value' (AAAA-MM-DD)")

fun parseFactor(field: String, value: String): Factor =
    runCatching { Factor.parse(value) }.getOrNull()
        ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "Fator inválido em '$field': '$value' (positivo, até 6 casas decimais)")

private fun uuidOrNull(value: String) = runCatching { UUID.fromString(value) }.getOrNull()
