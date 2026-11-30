package io.github.leand12.grocy.settings

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.tables.references.APP_SETTING
import io.github.leand12.grocy.io
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.jooq.DSLContext
import org.jooq.JSONB

private const val DUE_SOON_DAYS = "due_soon_days"

/**
 * As definições da casa (docs/clientes.md, Definições da casa), uma por linha de `app_setting`. Uma
 * chave que ainda não foi gravada tem o valor por omissão.
 */
class SettingsService(private val db: DSLContext) {

    suspend fun get(): SettingsDto = db.io { it.houseSettings() }

    /** Grava o objeto inteiro. */
    suspend fun put(input: SettingsDto): SettingsDto {
        if (input.dueSoonDays !in DUE_SOON_DAYS_RANGE) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "invalid_value",
                "Os dias de aviso vão de ${DUE_SOON_DAYS_RANGE.first} a ${DUE_SOON_DAYS_RANGE.last}",
            )
        }
        db.io { it.save(DUE_SOON_DAYS, JsonPrimitive(input.dueSoonDays)) }
        return input
    }

    private fun DSLContext.save(key: String, value: JsonPrimitive) {
        insertInto(APP_SETTING)
            .set(APP_SETTING.KEY, key)
            .set(APP_SETTING.VALUE, JSONB.valueOf(value.toString()))
            .onConflict(APP_SETTING.KEY)
            .doUpdate()
            .set(APP_SETTING.VALUE, JSONB.valueOf(value.toString()))
            .execute()
    }
}

/** Lidas com este [DSLContext], para o pull as ler do mesmo snapshot que o resto. */
internal fun DSLContext.houseSettings(): SettingsDto {
    val stored = selectFrom(APP_SETTING).fetch().associate { it.key to Json.parseToJsonElement(it.value.data()).jsonPrimitive }
    return SettingsDto(dueSoonDays = stored[DUE_SOON_DAYS]?.intOrNull ?: DEFAULT_DUE_SOON_DAYS)
}

fun Route.settingsRoutes(settings: SettingsService) {
    route("/settings") {
        get { call.respond(settings.get()) }
        put { call.respond(settings.put(call.receive<SettingsDto>())) }
    }
}
