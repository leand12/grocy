package io.github.leand12.grocy.recipes

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.catalog.toBigDecimal
import io.github.leand12.grocy.catalog.toProductBase
import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.catalog.validName
import io.github.leand12.grocy.db.enums.IngredientStockRule
import io.github.leand12.grocy.db.enums.StockMode
import io.github.leand12.grocy.db.tables.records.RecipeIngredientRecord
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.db.tables.references.RECIPE
import io.github.leand12.grocy.db.tables.references.RECIPE_INGREDIENT
import io.github.leand12.grocy.db.tables.references.STOCK_LOT
import io.github.leand12.grocy.io
import io.github.leand12.grocy.notFound
import io.github.leand12.grocy.parseLiteral
import io.github.leand12.grocy.parsePositiveQuantity
import io.github.leand12.grocy.parseServings
import io.github.leand12.grocy.parseUuid
import io.github.leand12.grocy.stock.inStock
import io.github.leand12.grocy.units.Quantity
import io.ktor.http.HttpStatusCode
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.exception.DataAccessException
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import java.util.UUID

/**
 * Receitas e os seus ingredientes, só online. As regras estão em docs/receitas.md; cozinhar é uma
 * operação de stock (StockService.cook).
 */
class RecipeService(private val db: DSLContext) {

    /** Com quantos ingredientes não chegam para as porções de cada receita, para a lista o dizer sem abrir nenhuma. */
    suspend fun list(includeArchived: Boolean): List<RecipeSummaryDto> = db.io { ctx ->
        val recipes = ctx.selectFrom(RECIPE)
            .where(if (includeArchived) DSL.noCondition() else RECIPE.ARCHIVED_AT.isNull)
            .orderBy(RECIPE.NAME)
            .fetch()
        val ingredients = ctx.selectFrom(RECIPE_INGREDIENT)
            .where(RECIPE_INGREDIENT.RECIPE_ID.`in`(recipes.map { it.id }))
            .orderBy(RECIPE_INGREDIENT.SORT_ORDER, RECIPE_INGREDIENT.ID)
            .fetch()
            .groupBy { it.recipeId }
        val stock = ctx.stockOf(ingredients.values.flatten().map { it.productId }.toSet())
        recipes.map { recipe ->
            val base = recipe.servings!!.toQuantity()
            val lines = availability(ingredients[recipe.id].orEmpty(), base, base, stock)
            recipe.toSummaryDto(missing = lines.count { !it.enough })
        }
    }

    suspend fun get(id: UUID): RecipeDto = db.io { ctx ->
        val recipe = ctx.fetchOne(RECIPE, RECIPE.ID.eq(id)) ?: throw recipeNotFound()
        recipe.toDto(ctx.ingredientsOf(id))
    }

    suspend fun create(input: RecipeInput): RecipeDto {
        val values = input.toValues()
        val id = db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                val id = tx.insertInto(RECIPE).set(values.columns()).returningResult(RECIPE.ID).fetchSingle().value1()!!
                tx.writeIngredients(id, input.ingredients)
                id
            }
        }
        return get(id)
    }

    /** Substitui a receita inteira, ingredientes incluídos. Sem controlo de concorrência: fica a última. */
    suspend fun update(id: UUID, input: RecipeInput): RecipeDto {
        val values = input.toValues()
        db.io { ctx ->
            ctx.transaction { cfg ->
                val tx = DSL.using(cfg)
                if (tx.update(RECIPE).set(values.columns()).where(RECIPE.ID.eq(id)).execute() == 0) throw recipeNotFound()
                tx.writeIngredients(id, input.ingredients)
            }
        }
        return get(id)
    }

    suspend fun setArchived(id: UUID, archived: Boolean): RecipeDto {
        val updated = db.io {
            it.update(RECIPE)
                .set(
                    RECIPE.ARCHIVED_AT,
                    if (archived) DSL.coalesce(RECIPE.ARCHIVED_AT, DSL.currentOffsetDateTime())
                    else DSL.castNull(SQLDataType.TIMESTAMPWITHTIMEZONE),
                )
                .where(RECIPE.ID.eq(id))
                .execute()
        }
        if (updated == 0) throw recipeNotFound()
        return get(id)
    }

    /** Só se apaga uma receita fora do plano; os batches de quem a cozinhou ficam, sem a receita. */
    suspend fun delete(id: UUID) {
        val deleted = try {
            db.io { it.deleteFrom(RECIPE).where(RECIPE.ID.eq(id)).execute() }
        } catch (e: DataAccessException) {
            if (e.sqlState() != "23503") throw e
            throw ApiException(HttpStatusCode.Conflict, "recipe_in_use", "A receita está no plano de refeições: arquiva-a em vez de a apagar")
        }
        if (deleted == 0) throw recipeNotFound()
    }

    /**
     * O que é preciso para [servingsText] porções (por omissão, as da receita) e se o stock chega
     * (docs/receitas.md, Disponibilidade).
     */
    suspend fun availability(id: UUID, servingsText: String?): RecipeAvailabilityDto = db.io { ctx ->
        val recipe = ctx.fetchOne(RECIPE, RECIPE.ID.eq(id)) ?: throw recipeNotFound()
        val base = recipe.servings!!.toQuantity()
        val servings = servingsText?.let { parseServings("servings", it) } ?: base
        val ingredients = ctx.ingredientsOf(id)
        val lines = availability(ingredients, base, servings, ctx.stockOf(ingredients.map { it.productId }.toSet()))
        RecipeAvailabilityDto(servings.toString(), lines.all { it.enough }, lines)
    }

    private fun recipeNotFound() = notFound("recipe_not_found", "Receita não encontrada")
}

/** O stock que decide se um ingrediente chega: o modo de cada produto e as quantidades dos lotes com stock (NULL = "há"). */
private class StockView(private val modes: Map<UUID?, StockMode?>, private val lots: Map<UUID, List<Quantity?>>) {
    fun byQuantity(productId: UUID) = modes[productId] == StockMode.quantity

    fun has(productId: UUID) = lots.containsKey(productId)

    fun total(productId: UUID) = lots[productId].orEmpty().filterNotNull().fold(Quantity.ZERO, Quantity::plus)
}

private fun DSLContext.stockOf(productIds: Set<UUID>): StockView {
    val modes = select(PRODUCT.ID, PRODUCT.STOCK_MODE).from(PRODUCT).where(PRODUCT.ID.`in`(productIds)).fetchMap(PRODUCT.ID, PRODUCT.STOCK_MODE)
    val lots = select(STOCK_LOT.PRODUCT_ID, STOCK_LOT.QTY).from(STOCK_LOT)
        .where(STOCK_LOT.PRODUCT_ID.`in`(productIds), inStock)
        .fetch()
        .groupBy({ it.value1()!! }, { it.value2()?.toQuantity() })
    return StockView(modes, lots)
}

/**
 * Um ingrediente `consume` com quantidade, de um produto por quantidade, chega se o stock do produto
 * cobrir todos os ingredientes desse produto. `check`, q.b. e produtos por presença chegam se houver.
 */
private fun availability(ingredients: List<RecipeIngredientRecord>, base: Quantity, servings: Quantity, stock: StockView): List<IngredientAvailabilityDto> {
    fun RecipeIngredientRecord.isConsumed() = stockRule == IngredientStockRule.consume && qty != null && stock.byQuantity(productId)
    val neededByProduct = ingredients.filter { it.isConsumed() }
        .groupBy({ it.productId }, { it.qty!!.toQuantity().scale(servings, base) })
        .mapValues { (_, parts) -> parts.fold(Quantity.ZERO, Quantity::plus) }

    return ingredients.map { ingredient ->
        val productId = ingredient.productId
        IngredientAvailabilityDto(
            ingredientId = ingredient.id!!.toString(),
            productId = productId.toString(),
            stockRule = ingredient.stockRule!!.literal,
            needed = ingredient.qty?.toQuantity()?.scale(servings, base)?.toString(),
            inStock = if (stock.byQuantity(productId)) stock.total(productId).toString() else null,
            enough = when {
                ingredient.stockRule == IngredientStockRule.ignore -> true
                ingredient.isConsumed() -> stock.total(productId) >= neededByProduct.getValue(productId)
                else -> stock.has(productId)
            },
        )
    }
}

private fun DSLContext.ingredientsOf(recipeId: UUID): List<RecipeIngredientRecord> =
    selectFrom(RECIPE_INGREDIENT)
        .where(RECIPE_INGREDIENT.RECIPE_ID.eq(recipeId))
        .orderBy(RECIPE_INGREDIENT.SORT_ORDER, RECIPE_INGREDIENT.ID)
        .fetch()

/** Substitui os ingredientes da receita pelos de [inputs], pela ordem dada. */
private fun DSLContext.writeIngredients(recipeId: UUID, inputs: List<IngredientInput>) {
    deleteFrom(RECIPE_INGREDIENT).where(RECIPE_INGREDIENT.RECIPE_ID.eq(recipeId)).execute()
    inputs.forEachIndexed { index, input ->
        val field = "ingredients[$index]"
        val productId = parseUuid("$field.productId", input.productId)
        val product = fetchOne(PRODUCT, PRODUCT.ID.eq(productId))
            ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_reference", "O produto $productId não existe")
        val unitId = input.unitId?.let { parseUuid("$field.unitId", it) }
        val stockRule = parseLiteral<IngredientStockRule>("$field.stockRule", input.stockRule)
        val qty = input.qty?.let { text ->
            val written = parsePositiveQuantity("$field.qty", text)
            val base = unitId?.let { toProductBase(productId, product.dimension, written, it) } ?: written
            if (base == Quantity.ZERO) throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "'$field.qty' fica a zero na unidade base")
            base
        }
        if (qty == null && unitId != null) {
            throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "'$field': um ingrediente q.b. não tem unidade")
        }
        insertInto(RECIPE_INGREDIENT)
            .set(RECIPE_INGREDIENT.RECIPE_ID, recipeId)
            .set(RECIPE_INGREDIENT.SORT_ORDER, index)
            .set(RECIPE_INGREDIENT.SECTION, input.section?.trim()?.ifEmpty { null })
            .set(RECIPE_INGREDIENT.PRODUCT_ID, productId)
            .set(RECIPE_INGREDIENT.QTY, qty?.toBigDecimal())
            .set(RECIPE_INGREDIENT.UNIT_ID, unitId)
            .set(RECIPE_INGREDIENT.NOTE, input.note?.trim()?.ifEmpty { null })
            .set(RECIPE_INGREDIENT.STOCK_RULE, stockRule)
            .execute()
    }
}

private class RecipeValues(
    val name: String,
    val instructions: String?,
    val servings: Quantity,
    val prepMinutes: Int?,
    val sourceUrl: String?,
) {
    fun columns(): Map<Field<*>, Any?> = mapOf(
        RECIPE.NAME to name,
        RECIPE.INSTRUCTIONS to instructions,
        RECIPE.SERVINGS to servings.toBigDecimal(),
        RECIPE.PREP_MINUTES to prepMinutes,
        RECIPE.SOURCE_URL to sourceUrl,
    )
}

private fun RecipeInput.toValues(): RecipeValues {
    if ((prepMinutes ?: 0) < 0) throw ApiException(HttpStatusCode.BadRequest, "invalid_value", "O tempo de preparação não pode ser negativo")
    return RecipeValues(
        name = validName(name, maxLength = 200),
        instructions = instructions?.trim()?.ifEmpty { null },
        servings = parseServings("servings", servings),
        prepMinutes = prepMinutes,
        sourceUrl = sourceUrl?.trim()?.ifEmpty { null },
    )
}
