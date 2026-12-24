package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.enums.DueKind
import io.github.leand12.grocy.db.enums.StockMode
import io.github.leand12.grocy.db.enums.UnitDimension
import io.github.leand12.grocy.db.tables.records.CategoryRecord
import io.github.leand12.grocy.db.tables.references.CATEGORY
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.db.tables.references.UNIT
import io.github.leand12.grocy.io
import io.github.leand12.grocy.notFound
import io.github.leand12.grocy.parseLiteral
import io.github.leand12.grocy.parseUuid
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
import org.jooq.Field
import org.jooq.impl.DSL
import java.util.UUID

/**
 * As categorias, em árvore (docs/catalogo.md, Categorias): o nome, a de cima, os valores herdados e as
 * sugestões para um produto novo. O serviço recusa os ciclos, e apagar uma passa as filhas e os produtos
 * para a categoria de cima.
 */
class CategoryService(private val db: DSLContext) {

    suspend fun list(): List<CategoryDetailDto> = db.io { ctx ->
        ctx.selectFrom(CATEGORY).orderBy(CATEGORY.SORT_ORDER, CATEGORY.NAME).fetch().map { ctx.detail(it) }
    }

    suspend fun create(input: CategoryInput): CategoryDetailDto {
        val values = input.toValues()
        val id = db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                tx.lockTree()
                tx.requireSuggestedUnit(values)
                val id = tx.insertInto(CATEGORY).set(values.columns()).returningResult(CATEGORY.ID).fetchSingle().value1()!!
                tx.replaceRules(RuleOwner.Category(id), values.rules)
                id
            }
        }
        return get(id)
    }

    suspend fun update(id: UUID, input: CategoryInput): CategoryDetailDto {
        val values = input.toValues()
        db.io { ctx ->
            ctx.transaction { cfg ->
                val tx = DSL.using(cfg)
                val parents = tx.lockTree()
                if (id !in parents) throw categoryNotFound()
                // Subindo a partir da nova categoria de cima, não se pode chegar a esta.
                var above = values.parentId
                while (above != null) {
                    if (above == id) {
                        throw ApiException(HttpStatusCode.BadRequest, "category_cycle", "Uma categoria não pode ficar dentro de si própria")
                    }
                    above = parents[above]
                }
                tx.requireSuggestedUnit(values)
                tx.update(CATEGORY).set(values.columns()).where(CATEGORY.ID.eq(id)).execute()
                tx.replaceRules(RuleOwner.Category(id), values.rules)
            }
        }
        return get(id)
    }

    /** As subcategorias e os produtos passam para a categoria de cima; as regras dela vão com ela. */
    suspend fun delete(id: UUID) {
        db.io { ctx ->
            ctx.transaction { cfg ->
                val tx = DSL.using(cfg)
                val parents = tx.lockTree()
                if (id !in parents) throw categoryNotFound()
                val above = parents[id]
                tx.update(CATEGORY).set(CATEGORY.PARENT_ID, above).where(CATEGORY.PARENT_ID.eq(id)).execute()
                tx.update(PRODUCT).set(PRODUCT.CATEGORY_ID, above).where(PRODUCT.CATEGORY_ID.eq(id)).execute()
                tx.deleteFrom(CATEGORY).where(CATEGORY.ID.eq(id)).execute()
            }
        }
    }

    private suspend fun get(id: UUID): CategoryDetailDto = db.io { ctx ->
        ctx.fetchOne(CATEGORY, CATEGORY.ID.eq(id))?.let { ctx.detail(it) }
    } ?: throw categoryNotFound()

    /**
     * Bloqueia as categorias todas, e devolve a de cima de cada uma: duas edições ao mesmo tempo podiam
     * fechar um ciclo que nenhuma das duas via. Uma casa tem poucas categorias.
     */
    private fun DSLContext.lockTree(): Map<UUID, UUID?> =
        select(CATEGORY.ID, CATEGORY.PARENT_ID).from(CATEGORY).forUpdate().fetch().associate { it.value1()!! to it.value2() }

    /** A unidade sugerida tem de ser uma unidade da dimensão sugerida. */
    private fun DSLContext.requireSuggestedUnit(values: CategoryValues) {
        val unitId = values.displayUnitId ?: return
        val dimension = select(UNIT.DIMENSION).from(UNIT).where(UNIT.ID.eq(unitId)).fetchOne()?.value1()
        if (values.dimension == null || dimension != values.dimension) {
            throw ApiException(HttpStatusCode.BadRequest, "invalid_value", "A unidade sugerida tem de ser da dimensão sugerida")
        }
    }

    private fun categoryNotFound() = notFound("category_not_found", "Categoria não encontrada")
}

private class CategoryValues(
    val name: String,
    val sortOrder: Int,
    val parentId: UUID?,
    val dueKind: DueKind?,
    val dimension: UnitDimension?,
    val displayUnitId: UUID?,
    val stockMode: StockMode?,
    val rules: Rules,
    val profileKey: String?,
    val updatePreservation: Boolean,
) {
    fun columns(): Map<Field<*>, Any?> = buildMap {
        put(CATEGORY.NAME, name)
        put(CATEGORY.SORT_ORDER, sortOrder)
        put(CATEGORY.PARENT_ID, parentId)
        put(CATEGORY.DUE_KIND, dueKind)
        put(CATEGORY.DIMENSION, dimension)
        put(CATEGORY.DISPLAY_UNIT_ID, displayUnitId)
        put(CATEGORY.STOCK_MODE, stockMode)
        if (updatePreservation || profileKey != null) put(CATEGORY.PROFILE_KEY, profileKey)
    }
}

private fun CategoryInput.toValues() = CategoryValues(
    name = validName(name),
    sortOrder = sortOrder,
    parentId = parentId?.let { parseUuid("parentId", it) },
    dueKind = dueKind?.let { parseLiteral<DueKind>("dueKind", it) },
    dimension = dimension?.let { parseLiteral<UnitDimension>("dimension", it) },
    displayUnitId = displayUnitId?.let { parseUuid("displayUnitId", it) },
    stockMode = stockMode?.let { parseLiteral<StockMode>("stockMode", it) },
    rules = parseRules(dueRules, locationRules),
    profileKey = validatedProfile(profileKey),
    updatePreservation = updatePreservation,
)

internal fun CategoryRecord.toDto() = CategoryDto(
    id = id!!.toString(),
    name = name,
    sortOrder = sortOrder!!,
    parentId = parentId?.toString(),
    dueKind = dueKind?.literal,
    dimension = dimension?.literal,
    displayUnitId = displayUnitId?.toString(),
    stockMode = stockMode?.literal,
    profileKey = profileKey,
)

private fun DSLContext.detail(category: CategoryRecord): CategoryDetailDto {
    val owner = RuleOwner.Category(category.id!!)
    return CategoryDetailDto(category.toDto(), dueRulesOf(owner), locationRulesOf(owner))
}

fun Route.categoryRoutes(categories: CategoryService) {
    route("/categories") {
        get { call.respond(categories.list()) }
        post { call.respond(HttpStatusCode.Created, categories.create(call.receive<CategoryInput>())) }
        put("/{id}") { call.respond(categories.update(call.uuidParameter("id"), call.receive<CategoryInput>())) }
        delete("/{id}") {
            categories.delete(call.uuidParameter("id"))
            call.respond(HttpStatusCode.NoContent)
        }
    }
}
