package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.enums.UnitDimension
import io.github.leand12.grocy.db.tables.records.UnitRecord
import io.github.leand12.grocy.db.tables.references.MEAL_OVERRIDE_ENTRY
import io.github.leand12.grocy.db.tables.references.MEAL_ROTATION_ENTRY
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.db.tables.references.PRODUCT_UNIT
import io.github.leand12.grocy.db.tables.references.RECIPE_INGREDIENT
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST_ITEM
import io.github.leand12.grocy.db.tables.references.UNIT
import io.github.leand12.grocy.io
import io.github.leand12.grocy.notFound
import io.github.leand12.grocy.parseFactor
import io.github.leand12.grocy.parseLiteral
import io.github.leand12.grocy.units.Factor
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
import org.jooq.impl.DSL
import java.util.UUID

/** Quantidades e fatores vão como texto decimal para não passarem por vírgula flutuante. */
@Serializable
data class UnitDto(
    val id: String,
    val code: String?,
    val name: String,
    val namePlural: String?,
    val abbreviation: String?,
    val dimension: String?,
    val toBase: String?,
    val isBase: Boolean,
    val isSystem: Boolean,
    val sortOrder: Int,
)

/** Sem dimensão nem fator, é uma unidade de embalagem (pacote, lata), que só converte via conversões do produto. */
@Serializable
data class UnitInput(
    val name: String,
    val namePlural: String? = null,
    val abbreviation: String? = null,
    val dimension: String? = null,
    val toBase: String? = null,
    val sortOrder: Int = 0,
)

/** As unidades do sistema vêm da migração V2 e não se editam; as outras são da casa. */
class UnitService(private val db: DSLContext) {

    suspend fun list(): List<UnitDto> = db.io { it.selectFrom(UNIT).orderBy(UNIT.SORT_ORDER, UNIT.NAME).fetch { r -> r.toDto() } }

    suspend fun create(input: UnitInput): UnitDto {
        val values = input.toValues()
        val id = db.io {
            it.insertInto(UNIT)
                .set(UNIT.NAME, values.name)
                .set(UNIT.NAME_PLURAL, values.namePlural)
                .set(UNIT.ABBREVIATION, values.abbreviation)
                .set(UNIT.DIMENSION, values.dimension)
                .set(UNIT.TO_BASE, values.toBase?.toBigDecimal())
                .set(UNIT.SORT_ORDER, values.sortOrder)
                .returningResult(UNIT.ID)
                .fetchSingle()
                .value1()!!
        }
        return get(id)
    }

    suspend fun update(id: UUID, input: UnitInput): UnitDto {
        val values = input.toValues()
        db.io { ctx ->
            ctx.transaction { cfg ->
                val tx = DSL.using(cfg)
                val current = tx.customUnit(id)
                // Mudar a dimensão pode deixar de converter quantidades já escritas nesta unidade.
                if (values.dimension != current.dimension && tx.isUnitUsed(id)) {
                    throw ApiException(HttpStatusCode.Conflict, "unit_in_use", "A unidade está em uso: não se pode mudar a dimensão")
                }
                tx.update(UNIT)
                    .set(UNIT.NAME, values.name)
                    .set(UNIT.NAME_PLURAL, values.namePlural)
                    .set(UNIT.ABBREVIATION, values.abbreviation)
                    .set(UNIT.DIMENSION, values.dimension)
                    .set(UNIT.TO_BASE, values.toBase?.toBigDecimal())
                    .set(UNIT.SORT_ORDER, values.sortOrder)
                    .where(UNIT.ID.eq(id))
                    .execute()
            }
        }
        return get(id)
    }

    /** Uma unidade em uso não se apaga (FKs); o erro sai como 409 in_use. */
    suspend fun delete(id: UUID) {
        db.io { ctx ->
            ctx.customUnit(id)
            ctx.deleteFrom(UNIT).where(UNIT.ID.eq(id)).execute()
        }
    }

    private suspend fun get(id: UUID): UnitDto = db.io { it.fetchOne(UNIT, UNIT.ID.eq(id)) }?.toDto() ?: throw unitNotFound()

    private fun DSLContext.customUnit(id: UUID): UnitRecord {
        val unit = fetchOne(UNIT, UNIT.ID.eq(id)) ?: throw unitNotFound()
        if (unit.isSystem!!) throw ApiException(HttpStatusCode.Forbidden, "system_unit", "As unidades do sistema não se alteram")
        return unit
    }

    private fun DSLContext.isUnitUsed(id: UUID) =
        fetchExists(PRODUCT, PRODUCT.DISPLAY_UNIT_ID.eq(id)) ||
            fetchExists(PRODUCT_UNIT, PRODUCT_UNIT.UNIT_ID.eq(id)) ||
            fetchExists(RECIPE_INGREDIENT, RECIPE_INGREDIENT.UNIT_ID.eq(id)) ||
            fetchExists(SHOPPING_LIST_ITEM, SHOPPING_LIST_ITEM.UNIT_ID.eq(id)) ||
            fetchExists(MEAL_ROTATION_ENTRY, MEAL_ROTATION_ENTRY.UNIT_ID.eq(id)) ||
            fetchExists(MEAL_OVERRIDE_ENTRY, MEAL_OVERRIDE_ENTRY.UNIT_ID.eq(id))

    private fun unitNotFound() = notFound("unit_not_found", "Unidade não encontrada")

    private class UnitValues(
        val name: String,
        val namePlural: String?,
        val abbreviation: String?,
        val dimension: UnitDimension?,
        val toBase: Factor?,
        val sortOrder: Int,
    )

    private fun UnitInput.toValues(): UnitValues {
        if ((dimension == null) != (toBase == null)) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "invalid_value",
                "A dimensão e o fator vêm juntos; sem nenhum dos dois, a unidade é uma embalagem",
            )
        }
        return UnitValues(
            name = validName(name, maxLength = 50),
            namePlural = namePlural?.trim()?.ifEmpty { null },
            abbreviation = abbreviation?.trim()?.ifEmpty { null },
            dimension = dimension?.let { parseLiteral<UnitDimension>("dimension", it) },
            toBase = toBase?.let { parseFactor("toBase", it) },
            sortOrder = sortOrder,
        )
    }
}

// O jOOQ marca como anuláveis as colunas NOT NULL com valor por omissão; lidas da base vêm sempre preenchidas.
internal fun UnitRecord.toDto() = UnitDto(
    id = id!!.toString(),
    code = code,
    name = name,
    namePlural = namePlural,
    abbreviation = abbreviation,
    dimension = dimension?.literal,
    toBase = toBase?.toFactor()?.toString(),
    isBase = isBase!!,
    isSystem = isSystem!!,
    sortOrder = sortOrder!!,
)

fun Route.unitRoutes(units: UnitService) {
    route("/units") {
        get { call.respond(units.list()) }
        post { call.respond(HttpStatusCode.Created, units.create(call.receive<UnitInput>())) }
        put("/{id}") { call.respond(units.update(call.uuidParameter("id"), call.receive<UnitInput>())) }
        delete("/{id}") {
            units.delete(call.uuidParameter("id"))
            call.respond(HttpStatusCode.NoContent)
        }
    }
}
