package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.db.tables.records.UnitRecord
import io.github.leand12.grocy.db.tables.references.UNIT
import io.github.leand12.grocy.io
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.serialization.Serializable
import org.jooq.DSLContext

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
)

fun Route.unitRoutes(db: DSLContext) {
    get("/units") {
        val units = db.io { it.selectFrom(UNIT).orderBy(UNIT.SORT_ORDER, UNIT.NAME).fetch { record -> record.toDto() } }
        call.respond(units)
    }
}

// O jOOQ marca como anuláveis as colunas NOT NULL com valor por omissão; lidas da base vêm sempre preenchidas.
private fun UnitRecord.toDto() = UnitDto(
    id = id!!.toString(),
    code = code,
    name = name,
    namePlural = namePlural,
    abbreviation = abbreviation,
    dimension = dimension?.literal,
    toBase = toBase?.stripTrailingZeros()?.toPlainString(),
    isBase = isBase!!,
    isSystem = isSystem!!,
)
