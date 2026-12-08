package io.github.leand12.grocy.plan

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.catalog.toBigDecimal
import io.github.leand12.grocy.catalog.toProductBase
import io.github.leand12.grocy.catalog.validName
import io.github.leand12.grocy.db.enums.MealEntryKind
import io.github.leand12.grocy.db.tables.records.MealRotationRecord
import io.github.leand12.grocy.db.tables.references.MEAL_OVERRIDE
import io.github.leand12.grocy.db.tables.references.MEAL_OVERRIDE_ENTRY
import io.github.leand12.grocy.db.tables.references.MEAL_ROTATION
import io.github.leand12.grocy.db.tables.references.MEAL_ROTATION_ENTRY
import io.github.leand12.grocy.db.tables.references.MEAL_SLOT
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.db.tables.references.RECIPE
import io.github.leand12.grocy.db.tables.references.STOCK_BATCH
import io.github.leand12.grocy.io
import io.github.leand12.grocy.notFound
import io.github.leand12.grocy.parseDate
import io.github.leand12.grocy.parseLiteral
import io.github.leand12.grocy.parsePositiveQuantity
import io.github.leand12.grocy.parseServings
import io.github.leand12.grocy.parseUuid
import io.github.leand12.grocy.units.Quantity
import io.ktor.http.HttpStatusCode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.exception.DataAccessException
import org.jooq.impl.DSL

/**
 * O plano de refeições: rotações de N semanas, alterações pontuais e o plano resolvido de cada data.
 * As regras estão em docs/plano.md.
 */
class PlanService(private val db: DSLContext) {

    suspend fun rotations(): List<RotationSummaryDto> = db.io {
        it.selectFrom(MEAL_ROTATION).orderBy(MEAL_ROTATION.STARTS_ON).fetch { r -> r.toSummaryDto() }
    }

    suspend fun rotation(id: UUID): RotationDto = db.io { ctx ->
        val rotation = ctx.fetchOne(MEAL_ROTATION, MEAL_ROTATION.ID.eq(id)) ?: throw rotationNotFound()
        val order = ctx.slotOrder()
        val cells = ctx.selectFrom(MEAL_ROTATION_ENTRY)
            .where(MEAL_ROTATION_ENTRY.ROTATION_ID.eq(id))
            .orderBy(MEAL_ROTATION_ENTRY.SORT_ORDER, MEAL_ROTATION_ENTRY.ID)
            .fetch()
            .groupBy { Triple(it.weekIndex.toInt(), it.weekday.toInt(), it.slotId) }
            .entries
            .sortedWith(compareBy({ it.key.first }, { it.key.second }, { order[it.key.third] }))
            .map { (cell, entries) -> RotationCellDto(cell.first, cell.second, cell.third.toString(), entries.map { it.toDto() }) }
        RotationDto(rotation.id!!.toString(), rotation.name, rotation.weekCount.toInt(), rotation.startsOn.toString(), rotation.endsOn?.toString(), cells)
    }

    /**
     * Cria uma rotação. Se a rotação ativa no início dela não tem fim e começou antes, passa a terminar
     * onde a nova começa; qualquer outra sobreposição é recusada.
     */
    suspend fun createRotation(input: RotationInput): RotationDto {
        val values = input.toValues()
        val id = rejectingOverlap {
            db.io { ctx ->
                ctx.transactionResult { cfg ->
                    val tx = DSL.using(cfg)
                    tx.update(MEAL_ROTATION)
                        .set(MEAL_ROTATION.ENDS_ON, values.startsOn)
                        .where(MEAL_ROTATION.ENDS_ON.isNull, MEAL_ROTATION.STARTS_ON.lt(values.startsOn))
                        .execute()
                    tx.insertInto(MEAL_ROTATION).set(values.columns()).returningResult(MEAL_ROTATION.ID).fetchSingle().value1()!!
                }
            }
        }
        return rotation(id)
    }

    suspend fun updateRotation(id: UUID, input: RotationInput): RotationDto {
        val values = input.toValues()
        rejectingOverlap {
            db.io { ctx ->
                ctx.transaction { cfg ->
                    val tx = DSL.using(cfg)
                    tx.selectFrom(MEAL_ROTATION).where(MEAL_ROTATION.ID.eq(id)).forUpdate().fetchOne() ?: throw rotationNotFound()
                    val lost = tx.fetchExists(MEAL_ROTATION_ENTRY, MEAL_ROTATION_ENTRY.ROTATION_ID.eq(id), MEAL_ROTATION_ENTRY.WEEK_INDEX.ge(values.weekCount))
                    if (lost) {
                        throw ApiException(HttpStatusCode.Conflict, "rotation_weeks_in_use", "Há entradas nas semanas que desapareciam; esvazia-as primeiro")
                    }
                    // A FK (rotation_id, week_count) copia o número de semanas para as entradas.
                    tx.update(MEAL_ROTATION).set(values.columns()).where(MEAL_ROTATION.ID.eq(id)).execute()
                }
            }
        }
        return rotation(id)
    }

    /** As entradas vão com ela; as alterações pontuais ficam. */
    suspend fun deleteRotation(id: UUID) {
        if (db.io { it.deleteFrom(MEAL_ROTATION).where(MEAL_ROTATION.ID.eq(id)).execute() } == 0) throw rotationNotFound()
    }

    /** Substitui as entradas de uma refeição (semana, dia, refeição) da rotação. */
    suspend fun putCell(rotationId: UUID, week: Int, weekday: Int, slotId: UUID, input: EntriesInput): RotationCellDto {
        requireWeekday(weekday)
        val entries = db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                val rotation = tx.selectFrom(MEAL_ROTATION).where(MEAL_ROTATION.ID.eq(rotationId)).forUpdate().fetchOne() ?: throw rotationNotFound()
                if (week !in 0 until rotation.weekCount) {
                    throw ApiException(HttpStatusCode.BadRequest, "invalid_value", "A rotação tem ${rotation.weekCount} semanas (de 0 a ${rotation.weekCount - 1})")
                }
                tx.requireSlot(slotId)
                val cell = MEAL_ROTATION_ENTRY.ROTATION_ID.eq(rotationId)
                    .and(MEAL_ROTATION_ENTRY.WEEK_INDEX.eq(week.toShort()))
                    .and(MEAL_ROTATION_ENTRY.WEEKDAY.eq(weekday.toShort()))
                    .and(MEAL_ROTATION_ENTRY.SLOT_ID.eq(slotId))
                tx.deleteFrom(MEAL_ROTATION_ENTRY).where(cell).execute()
                input.entries.forEachIndexed { index, entry ->
                    tx.insertInto(MEAL_ROTATION_ENTRY)
                        .set(MEAL_ROTATION_ENTRY.ROTATION_ID, rotationId)
                        .set(MEAL_ROTATION_ENTRY.WEEK_COUNT, rotation.weekCount)
                        .set(MEAL_ROTATION_ENTRY.WEEK_INDEX, week.toShort())
                        .set(MEAL_ROTATION_ENTRY.WEEKDAY, weekday.toShort())
                        .set(MEAL_ROTATION_ENTRY.SLOT_ID, slotId)
                        .set(MEAL_ROTATION_ENTRY.SORT_ORDER, index)
                        .set(tx.entryValues("entries[$index]", entry).rotationColumns())
                        .execute()
                }
                tx.selectFrom(MEAL_ROTATION_ENTRY).where(cell).orderBy(MEAL_ROTATION_ENTRY.SORT_ORDER).fetch { it.toDto() }
            }
        }
        return RotationCellDto(week, weekday, slotId.toString(), entries)
    }

    /**
     * O plano de cada data entre [from] e [to] (inclusive), refeição a refeição: a alteração pontual,
     * se houver; senão, a rotação ativa nessa data, na semana `((D − início) / 7) mod semanas`.
     */
    suspend fun plan(from: LocalDate, to: LocalDate): List<MealPlanCellDto> {
        val days = ChronoUnit.DAYS.between(from, to)
        if (days !in 0 until MAX_DAYS) {
            throw ApiException(HttpStatusCode.BadRequest, "invalid_range", "De 'from' a 'to' vão de 1 a $MAX_DAYS dias")
        }
        return db.io { ctx -> ctx.resolvePlan(from, to).map { it.toDto() } }
    }

    /** Substitui as entradas de uma refeição numa data. Sem entradas, a refeição foi saltada (jantar fora). */
    suspend fun putOverride(date: LocalDate, slotId: UUID, input: EntriesInput): MealPlanCellDto {
        val entries = db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                tx.requireSlot(slotId)
                tx.insertInto(MEAL_OVERRIDE).set(MEAL_OVERRIDE.ON_DATE, date).set(MEAL_OVERRIDE.SLOT_ID, slotId).onConflictDoNothing().execute()
                val overrideId = tx.select(MEAL_OVERRIDE.ID).from(MEAL_OVERRIDE)
                    .where(MEAL_OVERRIDE.ON_DATE.eq(date), MEAL_OVERRIDE.SLOT_ID.eq(slotId))
                    .forUpdate()
                    .fetchSingle()
                    .value1()!!
                tx.deleteFrom(MEAL_OVERRIDE_ENTRY).where(MEAL_OVERRIDE_ENTRY.OVERRIDE_ID.eq(overrideId)).execute()
                input.entries.forEachIndexed { index, entry ->
                    tx.insertInto(MEAL_OVERRIDE_ENTRY)
                        .set(MEAL_OVERRIDE_ENTRY.OVERRIDE_ID, overrideId)
                        .set(MEAL_OVERRIDE_ENTRY.SORT_ORDER, index)
                        .set(tx.entryValues("entries[$index]", entry).overrideColumns())
                        .execute()
                }
                tx.selectFrom(MEAL_OVERRIDE_ENTRY).where(MEAL_OVERRIDE_ENTRY.OVERRIDE_ID.eq(overrideId)).orderBy(MEAL_OVERRIDE_ENTRY.SORT_ORDER).fetch { it.toDto() }
            }
        }
        return MealPlanCellDto(date.toString(), slotId.toString(), "override", null, null, entries, db.io { it.doneMeals(date, date)[date to slotId] })
    }

    /** Volta à rotação nessa data e refeição. */
    suspend fun deleteOverride(date: LocalDate, slotId: UUID) {
        val deleted = db.io { it.deleteFrom(MEAL_OVERRIDE).where(MEAL_OVERRIDE.ON_DATE.eq(date), MEAL_OVERRIDE.SLOT_ID.eq(slotId)).execute() }
        if (deleted == 0) throw notFound("override_not_found", "Não há alteração pontual nessa data e refeição")
    }

    /** Uma rotação sobreposta a outra é recusada pela restrição EXCLUDE (23P01). */
    private suspend fun <T> rejectingOverlap(block: suspend () -> T): T = try {
        block()
    } catch (e: DataAccessException) {
        if (e.sqlState() != "23P01") throw e
        throw ApiException(HttpStatusCode.Conflict, "rotation_overlap", "As datas sobrepõem-se às de outra rotação")
    }

    private companion object {
        const val MAX_DAYS = 62L
    }
}

/** Uma refeição numa data, já resolvida; serve ao plano e ao cálculo do que falta. */
internal class PlannedMeal(
    val date: LocalDate,
    val slotId: UUID,
    val source: String,
    val rotationId: UUID?,
    val week: Int?,
    val entries: List<PlannedEntry>,
    /** O "Cozinhei" que a fez, se já foi feita (docs/plano.md, Refeições feitas). */
    val done: MealDoneDto?,
) {
    fun toDto() = MealPlanCellDto(date.toString(), slotId.toString(), source, rotationId?.toString(), week, entries.map { it.toDto() }, done)
}

/**
 * O plano de cada data entre [from] e [to] (inclusive), pela ordem das refeições do dia: a alteração
 * pontual, se houver; senão, a rotação ativa nessa data. As refeições sem entradas só aparecem se forem
 * uma alteração pontual (saltadas).
 */
internal fun DSLContext.resolvePlan(from: LocalDate, to: LocalDate): List<PlannedMeal> {
    val slots = select(MEAL_SLOT.ID).from(MEAL_SLOT).orderBy(MEAL_SLOT.SORT_ORDER, MEAL_SLOT.NAME).fetch { it.value1()!! }
    val overrides = selectFrom(MEAL_OVERRIDE).where(MEAL_OVERRIDE.ON_DATE.between(from, to)).fetch()
    val overrideEntries = selectFrom(MEAL_OVERRIDE_ENTRY)
        .where(MEAL_OVERRIDE_ENTRY.OVERRIDE_ID.`in`(overrides.map { it.id }))
        .orderBy(MEAL_OVERRIDE_ENTRY.SORT_ORDER, MEAL_OVERRIDE_ENTRY.ID)
        .fetch()
        .groupBy({ it.overrideId }, { it.toPlanned() })
    val overrideAt = overrides.associateBy { it.onDate to it.slotId }
    val rotations = selectFrom(MEAL_ROTATION)
        .where(MEAL_ROTATION.STARTS_ON.le(to), MEAL_ROTATION.ENDS_ON.isNull.or(MEAL_ROTATION.ENDS_ON.gt(from)))
        .fetch()
    val rotationEntries = selectFrom(MEAL_ROTATION_ENTRY)
        .where(MEAL_ROTATION_ENTRY.ROTATION_ID.`in`(rotations.map { it.id }))
        .orderBy(MEAL_ROTATION_ENTRY.SORT_ORDER, MEAL_ROTATION_ENTRY.ID)
        .fetch()
        .groupBy({ RotationCell(it.rotationId, it.weekIndex.toInt(), it.weekday.toInt(), it.slotId) }, { it.toPlanned() })

    val done = doneMeals(from, to)

    return generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.flatMap { date ->
        val rotation = rotations.firstOrNull { it.isActiveOn(date) }
        val week = rotation?.weekOf(date)
        slots.mapNotNull { slot ->
            val override = overrideAt[date to slot]
            if (override != null) {
                return@mapNotNull PlannedMeal(date, slot, "override", null, null, overrideEntries[override.id].orEmpty(), done[date to slot])
            }
            val entries = rotation?.let { rotationEntries[RotationCell(it.id!!, week!!, date.dayOfWeek.value, slot)] } ?: return@mapNotNull null
            PlannedMeal(date, slot, "rotation", rotation.id, week, entries, done[date to slot])
        }
    }.toList()
}

/** As refeições feitas entre [from] e [to]: os "Cozinhei" ligados a uma refeição e por desfazer. */
internal fun DSLContext.doneMeals(from: LocalDate, to: LocalDate): Map<Pair<LocalDate, UUID>, MealDoneDto> =
    selectFrom(STOCK_BATCH)
        .where(STOCK_BATCH.MEAL_DATE.between(from, to), STOCK_BATCH.MEAL_SLOT_ID.isNotNull, STOCK_BATCH.UNDONE_AT.isNull)
        .fetch()
        .associate { (it.mealDate!! to it.mealSlotId!!) to MealDoneDto(it.id.toString(), it.userId?.toString(), it.createdAt!!.toString()) }

private data class RotationCell(val rotationId: UUID, val week: Int, val weekday: Int, val slotId: UUID)

private fun MealRotationRecord.isActiveOn(date: LocalDate) = !startsOn.isAfter(date) && endsOn.let { it == null || date.isBefore(it) }

/** A semana do ciclo em [date]: 0 é a semana A. */
private fun MealRotationRecord.weekOf(date: LocalDate) = (ChronoUnit.DAYS.between(startsOn, date) / 7 % weekCount).toInt()

private fun DSLContext.slotOrder(): Map<UUID, Int> =
    select(MEAL_SLOT.ID).from(MEAL_SLOT).orderBy(MEAL_SLOT.SORT_ORDER, MEAL_SLOT.NAME).fetch { it.value1()!! }
        .withIndex().associate { (index, id) -> id to index }

private fun DSLContext.requireSlot(slotId: UUID) {
    if (!fetchExists(MEAL_SLOT, MEAL_SLOT.ID.eq(slotId))) throw notFound("meal_slot_not_found", "Refeição não encontrada")
}

private fun requireWeekday(weekday: Int) {
    if (weekday !in 1..7) throw ApiException(HttpStatusCode.BadRequest, "invalid_value", "O dia da semana vai de 1 (segunda) a 7 (domingo)")
}

private fun rotationNotFound() = notFound("rotation_not_found", "Rotação não encontrada")

private class RotationValues(val name: String, val weekCount: Short, val startsOn: LocalDate, val endsOn: LocalDate?) {
    fun columns(): Map<Field<*>, Any?> = mapOf(
        MEAL_ROTATION.NAME to name,
        MEAL_ROTATION.WEEK_COUNT to weekCount,
        MEAL_ROTATION.STARTS_ON to startsOn,
        MEAL_ROTATION.ENDS_ON to endsOn,
    )
}

private fun RotationInput.toValues(): RotationValues {
    if (weekCount !in 1..8) throw ApiException(HttpStatusCode.BadRequest, "invalid_value", "Uma rotação tem de 1 a 8 semanas")
    val start = parseDate("startsOn", startsOn)
    if (start.dayOfWeek != DayOfWeek.MONDAY) throw ApiException(HttpStatusCode.BadRequest, "invalid_starts_on", "Uma rotação começa numa segunda-feira")
    val end = endsOn?.let { parseDate("endsOn", it) }
    if (end != null && !end.isAfter(start)) throw ApiException(HttpStatusCode.BadRequest, "invalid_value", "O fim (exclusivo) tem de ser depois do início")
    return RotationValues(validName(name), weekCount.toShort(), start, end)
}

/** O conteúdo de uma entrada, já validado; serve às entradas das rotações e às das alterações pontuais. */
private class EntryValues(
    val kind: MealEntryKind,
    val recipeId: UUID?,
    val servings: Quantity?,
    val productId: UUID?,
    val qty: Quantity?,
    val unitId: UUID?,
    val note: String?,
) {
    fun rotationColumns(): Map<Field<*>, Any?> = mapOf(
        MEAL_ROTATION_ENTRY.KIND to kind,
        MEAL_ROTATION_ENTRY.RECIPE_ID to recipeId,
        MEAL_ROTATION_ENTRY.SERVINGS to servings?.toBigDecimal(),
        MEAL_ROTATION_ENTRY.PRODUCT_ID to productId,
        MEAL_ROTATION_ENTRY.QTY to qty?.toBigDecimal(),
        MEAL_ROTATION_ENTRY.UNIT_ID to unitId,
        MEAL_ROTATION_ENTRY.NOTE to note,
    )

    fun overrideColumns(): Map<Field<*>, Any?> = mapOf(
        MEAL_OVERRIDE_ENTRY.KIND to kind,
        MEAL_OVERRIDE_ENTRY.RECIPE_ID to recipeId,
        MEAL_OVERRIDE_ENTRY.SERVINGS to servings?.toBigDecimal(),
        MEAL_OVERRIDE_ENTRY.PRODUCT_ID to productId,
        MEAL_OVERRIDE_ENTRY.QTY to qty?.toBigDecimal(),
        MEAL_OVERRIDE_ENTRY.UNIT_ID to unitId,
        MEAL_OVERRIDE_ENTRY.NOTE to note,
    )
}

/** Valida uma entrada: cada tipo só tem os seus campos, e as referências têm de existir. */
private fun DSLContext.entryValues(field: String, input: MealEntryInput): EntryValues {
    val kind = parseLiteral<MealEntryKind>("$field.kind", input.kind)
    val note = input.note?.trim()?.ifEmpty { null }
    fun reject(detail: String): Nothing = throw ApiException(HttpStatusCode.BadRequest, "invalid_entry", "'$field': $detail")
    fun absent(vararg values: String?) = values.all { it == null }
    return when (kind) {
        MealEntryKind.recipe -> {
            if (!absent(input.productId, input.qty, input.unitId)) reject("uma receita não tem produto nem quantidade")
            val recipeId = parseUuid("$field.recipeId", input.recipeId ?: reject("falta a receita"))
            if (!fetchExists(RECIPE, RECIPE.ID.eq(recipeId))) {
                throw ApiException(HttpStatusCode.BadRequest, "invalid_reference", "A receita $recipeId não existe")
            }
            val servings = parseServings("$field.servings", input.servings ?: reject("faltam as porções"))
            EntryValues(kind, recipeId, servings, null, null, null, note)
        }
        MealEntryKind.product -> {
            if (!absent(input.recipeId, input.servings)) reject("um produto não tem receita nem porções")
            val productId = parseUuid("$field.productId", input.productId ?: reject("falta o produto"))
            val product = fetchOne(PRODUCT, PRODUCT.ID.eq(productId))
                ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_reference", "O produto $productId não existe")
            val written = parsePositiveQuantity("$field.qty", input.qty ?: reject("falta a quantidade"))
            val unitId = input.unitId?.let { parseUuid("$field.unitId", it) }
            val qty = unitId?.let { toProductBase(productId, product.dimension, written, it) } ?: written
            if (qty == Quantity.ZERO) throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "'$field.qty' fica a zero na unidade base")
            EntryValues(kind, null, null, productId, qty, unitId, note)
        }
        MealEntryKind.note -> {
            if (!absent(input.recipeId, input.servings, input.productId, input.qty, input.unitId)) reject("uma nota só tem o texto")
            EntryValues(kind, null, null, null, null, null, note ?: reject("falta o texto da nota"))
        }
    }
}

