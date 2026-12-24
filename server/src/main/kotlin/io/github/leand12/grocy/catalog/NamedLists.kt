package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.enums.StorageKind
import io.github.leand12.grocy.db.tables.references.STOCK_LOT
import io.github.leand12.grocy.io
import io.github.leand12.grocy.notFound
import io.github.leand12.grocy.parseLiteral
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
import org.jooq.impl.DSL
import java.util.UUID

/**
 * Localizações, lojas e refeições do dia: só nome (único, sem distinguir maiúsculas) e ordem, e nas
 * localizações o tipo de armazenamento ([storage]). Apagar uma deixa NULL onde era usada (lotes, listas); as
 * regras de localização que a usam vão com ela.
 */
class NamedListService<R : Record>(
    private val db: DSLContext,
    private val table: Table<R>,
    private val id: TableField<R, UUID?>,
    private val name: TableField<R, String?>,
    private val sortOrder: TableField<R, Int?>,
    private val notFoundCode: String,
    private val storage: TableField<R, StorageKind?>? = null,
) {
    private val fields = listOfNotNull(id, name, sortOrder, storage)

    suspend fun list(): List<NamedItemDto> = db.io { it.select(fields).from(table).orderBy(sortOrder, name).fetch(::toDto) }

    suspend fun create(input: NamedItemInput): NamedItemDto {
        val values = values(input)
        val newId = db.io { it.insertInto(table).set(values).returningResult(id).fetchSingle().value1()!! }
        return get(newId)
    }

    suspend fun update(itemId: UUID, input: NamedItemInput): NamedItemDto {
        val values = values(input)
        val updated = db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                if (storage != null) {
                    val old = tx.select(storage).from(table).where(id.eq(itemId)).forUpdate().fetchOne(storage)
                    if (old != values[storage]) tx.markForReview(itemId)
                }
                tx.update(table).set(values).where(id.eq(itemId)).execute()
            }
        }
        if (updated == 0) throw notFound()
        return get(itemId)
    }

    /** As colunas a escrever; numa localização, sem tipo de armazenamento é `ambient`. */
    private fun values(input: NamedItemInput): Map<TableField<R, *>, Any?> = buildMap {
        put(name, validName(input.name))
        put(sortOrder, input.sortOrder)
        storage?.let { put(it, input.storage?.let { kind -> parseLiteral<StorageKind>("storage", kind) } ?: StorageKind.ambient) }
    }

    private fun toDto(r: Record) = NamedItemDto(r[id]!!.toString(), r[name]!!, r[sortOrder]!!, storage?.let { r[it]?.literal })

    suspend fun delete(itemId: UUID) {
        val deleted = db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                if (storage != null) tx.markForReview(itemId)
                tx.deleteFrom(table).where(id.eq(itemId)).execute()
            }
        }
        if (deleted == 0) throw notFound()
    }

    /** Mudar a definição do sítio não é uma transferência. Não inventar uma data de descongelação. */
    private fun DSLContext.markForReview(itemId: UUID) {
        update(STOCK_LOT).set(STOCK_LOT.PRESERVATION_ISSUE, "verify")
            .where(STOCK_LOT.LOCATION_ID.eq(itemId), STOCK_LOT.PRESERVATION_ISSUE.isNull)
            .execute()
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
