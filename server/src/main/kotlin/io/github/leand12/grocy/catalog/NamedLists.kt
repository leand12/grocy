package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.io
import io.github.leand12.grocy.notFound
import io.github.leand12.grocy.uuidParameter
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import org.jooq.DSLContext
import org.jooq.Record
import org.jooq.Table
import org.jooq.TableField
import java.util.UUID

/**
 * Lojas, refeições do dia e categorias das receitas: só nome (único, sem distinguir maiúsculas) e ordem. Apagar uma
 * loja ou uma categoria deixa NULL onde era usada (lotes, listas, receitas); uma refeição em uso não se apaga.
 */
class NamedListService<R : Record>(
    private val db: DSLContext,
    private val table: Table<R>,
    private val id: TableField<R, UUID?>,
    private val name: TableField<R, String?>,
    private val sortOrder: TableField<R, Int?>,
    private val notFoundCode: String,
) {
    private val fields = listOf(id, name, sortOrder)

    suspend fun list(): List<NamedItemDto> = db.io { it.select(fields).from(table).orderBy(sortOrder, name).fetch(::toDto) }

    suspend fun create(input: NamedItemInput): NamedItemDto {
        val values = values(input)
        val newId = db.io { it.insertInto(table).set(values).returningResult(id).fetchSingle().value1()!! }
        return get(newId)
    }

    suspend fun update(itemId: UUID, input: NamedItemInput): NamedItemDto {
        val values = values(input)
        val updated = db.io { it.update(table).set(values).where(id.eq(itemId)).execute() }
        if (updated == 0) throw notFound()
        return get(itemId)
    }

    private fun values(input: NamedItemInput): Map<TableField<R, *>, Any?> = mapOf(name to validName(input.name), sortOrder to input.sortOrder)

    private fun toDto(r: Record) = NamedItemDto(r[id]!!.toString(), r[name]!!, r[sortOrder]!!)

    suspend fun delete(itemId: UUID) {
        val deleted = db.io { it.deleteFrom(table).where(id.eq(itemId)).execute() }
        if (deleted == 0) throw notFound()
    }

    private suspend fun get(itemId: UUID): NamedItemDto = db.io { it.select(fields).from(table).where(id.eq(itemId)).fetchOne(::toDto) } ?: throw notFound()

    private fun notFound() = notFound(notFoundCode, "Não encontrado")
}

fun Route.namedListRoutes(path: String, service: NamedListService<*>) {
    route(path) {
        get { call.respond(service.list()) }
        post { call.respond(HttpStatusCode.Created, service.create(call.receive<NamedItemInput>())) }
        put("/{id}") { call.respond(service.update(call.uuidParameter("id"), call.receive<NamedItemInput>())) }
        delete("/{id}") {
            service.delete(call.uuidParameter("id"))
            call.respond(HttpStatusCode.NoContent)
        }
    }
}

fun validName(name: String, maxLength: Int = 100): String = name.trim().also {
    if (it.isEmpty() || it.length > maxLength) {
        throw ApiException(HttpStatusCode.BadRequest, "invalid_name", "O nome tem de ter entre 1 e $maxLength caracteres")
    }
}
