package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.enums.UnitDimension
import io.github.leand12.grocy.db.tables.references.MEAL_OVERRIDE_ENTRY
import io.github.leand12.grocy.db.tables.references.MEAL_ROTATION_ENTRY
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.db.tables.references.PRODUCT_UNIT
import io.github.leand12.grocy.db.tables.references.RECIPE_INGREDIENT
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST_ITEM
import io.github.leand12.grocy.db.tables.references.UNIT
import io.github.leand12.grocy.money.Money
import io.github.leand12.grocy.units.Conversion
import io.github.leand12.grocy.units.Dimension
import io.github.leand12.grocy.units.Factor
import io.github.leand12.grocy.units.Quantity
import io.github.leand12.grocy.units.UnitConverter
import io.github.leand12.grocy.units.UnitDef
import io.ktor.http.HttpStatusCode
import org.jooq.DSLContext
import java.math.BigDecimal
import java.util.UUID

// Pontes entre os tipos do módulo shared (inteiros com escala fixa) e o numeric do PostgreSQL.

fun Quantity.toBigDecimal(): BigDecimal = BigDecimal.valueOf(milli, Quantity.SCALE)

fun BigDecimal.toQuantity() = Quantity(setScale(Quantity.SCALE).unscaledValue().longValueExact())

fun Factor.toBigDecimal(): BigDecimal = BigDecimal.valueOf(micro, Factor.SCALE)

fun BigDecimal.toFactor() = Factor(setScale(Factor.SCALE).unscaledValue().longValueExact())

fun Money.toBigDecimal(): BigDecimal = BigDecimal.valueOf(cents, Money.SCALE)

fun BigDecimal.toMoney() = Money(setScale(Money.SCALE).unscaledValue().longValueExact())

fun UnitDimension.toShared() = Dimension.valueOf(literal.uppercase())

/** O conversor de um produto com esta dimensão e estas conversões, sobre todas as unidades da base. */
fun DSLContext.unitConverter(dimension: UnitDimension, conversions: List<Conversion>): UnitConverter {
    val units = selectFrom(UNIT).fetch { UnitDef(it.id!!.toString(), it.dimension?.toShared(), it.toBase?.toFactor(), it.isBase!!) }
    return UnitConverter(dimension.toShared(), units, conversions)
}

/** As conversões de um produto: as dele e, numa variedade, as do pai para as unidades que ela não tem. */
fun DSLContext.conversionsOf(productId: UUID): List<Conversion> {
    val parentId = select(PRODUCT.PARENT_ID).from(PRODUCT).where(PRODUCT.ID.eq(productId)).fetchOne()?.value1()
    return inheritConversions(ownConversionsOf(productId), parentId?.let { ownConversionsOf(it) }.orEmpty())
}

/** Só as conversões guardadas no próprio produto. */
fun DSLContext.ownConversionsOf(productId: UUID): List<Conversion> =
    selectFrom(PRODUCT_UNIT)
        .where(PRODUCT_UNIT.PRODUCT_ID.eq(productId))
        .fetch { Conversion(it.unitId.toString(), it.unitQty.toQuantity(), it.baseQty.toQuantity()) }

fun DSLContext.requireConvertible(dimension: UnitDimension, conversions: List<Conversion>, unitIds: Collection<UUID>) {
    val converter = unitConverter(dimension, conversions)
    unitIds.firstOrNull { !converter.isConvertible(it.toString()) }?.let { throw unitNotConvertible(it) }
}

/** [quantity] escrita em [unitId], na unidade base do produto. */
fun DSLContext.toProductBase(productId: UUID, dimension: UnitDimension, quantity: Quantity, unitId: UUID): Quantity =
    unitConverter(dimension, conversionsOf(productId)).toBase(quantity, unitId.toString()) ?: throw unitNotConvertible(unitId)

private fun unitNotConvertible(unitId: UUID) = ApiException(
    HttpStatusCode.BadRequest,
    "unit_not_convertible",
    "A unidade $unitId não converte para a unidade base do produto; falta uma conversão do produto",
)

/** Unidades em que há quantidades deste produto escritas: ingredientes, itens de listas e entradas do plano. */
fun DSLContext.unitsUsedFor(productId: UUID): Set<UUID> =
    select(RECIPE_INGREDIENT.UNIT_ID).from(RECIPE_INGREDIENT).where(RECIPE_INGREDIENT.PRODUCT_ID.eq(productId))
        .union(select(SHOPPING_LIST_ITEM.UNIT_ID).from(SHOPPING_LIST_ITEM).where(SHOPPING_LIST_ITEM.PRODUCT_ID.eq(productId)))
        .union(select(MEAL_ROTATION_ENTRY.UNIT_ID).from(MEAL_ROTATION_ENTRY).where(MEAL_ROTATION_ENTRY.PRODUCT_ID.eq(productId)))
        .union(select(MEAL_OVERRIDE_ENTRY.UNIT_ID).from(MEAL_OVERRIDE_ENTRY).where(MEAL_OVERRIDE_ENTRY.PRODUCT_ID.eq(productId)))
        .fetch()
        .mapNotNull { it.value1() }
        .toSet()
