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
import kotlinx.serialization.Serializable
import org.jooq.DSLContext
import org.jooq.Record
import org.jooq.Table
import org.jooq.TableField
import java.util.UUID

@Serializable
data class NamedItemDto(val id: String, val name: String, val sortOrder: Int)

@Serializable
data class NamedItemInput(val name: String, val sortOrder: Int = 0)

/**
 * Categorias, localizações e lojas: só nome (único, sem distinguir maiúsculas) e ordem.
 * Apagar uma deixa NULL onde era usada (produtos, lotes, listas).
 */
class NamedListService<R : Record>(
    private val db: DSLContext,
    private val table: Table<R>,
    private val id: TableField<R, UUID?>,
    private val name: TableField<R, String?>,
    private val sortOrder: TableField<R, Int?>,
    private val notFoundCode: String,
) {
    suspend fun list(): List<NamedItemDto> = db.io {
        it.select(id, name, sortOrder).from(table).orderBy(sortOrder, name).fetch { r -> NamedItemDto(r.value1()!!.toString(), r.value2()!!, r.value3()!!) }
    }

    suspend fun create(input: NamedItemInput): NamedItemDto {
        val clean = validName(input.name)
        val newId = db.io {
            it.insertInto(table).set(name, clean).set(sortOrder, input.sortOrder).returningResult(id).fetchSingle().value1()!!
        }
        return get(newId)
    }

    suspend fun update(itemId: UUID, input: NamedItemInput): NamedItemDto {
        val clean = validName(input.name)
        val updated = db.io { it.update(table).set(name, clean).set(sortOrder, input.sortOrder).where(id.eq(itemId)).execute() }
        if (updated == 0) throw notFound()
        return get(itemId)
    }

    suspend fun delete(itemId: UUID) {
        if (db.io { it.deleteFrom(table).where(id.eq(itemId)).execute() } == 0) throw notFound()
    }

    private suspend fun get(itemId: UUID): NamedItemDto = db.io {
        it.select(id, name, sortOrder).from(table).where(id.eq(itemId)).fetchOne { r -> NamedItemDto(r.value1()!!.toString(), r.value2()!!, r.value3()!!) }
    } ?: throw notFound()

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
