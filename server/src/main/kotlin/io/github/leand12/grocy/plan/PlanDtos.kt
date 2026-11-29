package io.github.leand12.grocy.plan

import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.tables.records.MealOverrideEntryRecord
import io.github.leand12.grocy.db.tables.records.MealRotationEntryRecord
import io.github.leand12.grocy.db.tables.records.MealRotationRecord
import kotlinx.serialization.Serializable

// Datas em ISO 8601. `week` começa em 0 (a semana A) e `weekday` é o dia ISO (1 = segunda).
// Quantidades na unidade base do produto; num pedido, `qty` vem na unidade `unitId`.

/** `recipe` tem receita e porções; `product`, produto e quantidade; `note`, só a nota. */
@Serializable
data class MealEntryDto(
    val id: String,
    val kind: String,
    val recipeId: String?,
    val servings: String?,
    val productId: String?,
    val qty: String?,
    val unitId: String?,
    val note: String?,
)

@Serializable
data class MealEntryInput(
    val kind: String,
    val recipeId: String? = null,
    val servings: String? = null,
    val productId: String? = null,
    val qty: String? = null,
    val unitId: String? = null,
    val note: String? = null,
)

/** As entradas de uma refeição, pela ordem dada. Uma lista vazia deixa a refeição vazia (ou saltada, numa data). */
@Serializable
data class EntriesInput(val entries: List<MealEntryInput>)

/** `endsOn` é exclusivo; NULL quer dizer sem fim. */
@Serializable
data class RotationSummaryDto(val id: String, val name: String, val weekCount: Int, val startsOn: String, val endsOn: String?)

@Serializable
data class RotationDto(
    val id: String,
    val name: String,
    val weekCount: Int,
    val startsOn: String,
    val endsOn: String?,
    val cells: List<RotationCellDto>,
)

@Serializable
data class RotationCellDto(val week: Int, val weekday: Int, val slotId: String, val entries: List<MealEntryDto>)

@Serializable
data class RotationInput(val name: String, val weekCount: Int, val startsOn: String, val endsOn: String? = null)

/**
 * Uma refeição numa data, já resolvida. `source` é `override` (alteração pontual; sem entradas, a
 * refeição foi saltada) ou `rotation`, e nesse caso `rotationId` e `week` dizem de onde veio.
 */
@Serializable
data class MealPlanCellDto(
    val date: String,
    val slotId: String,
    val source: String,
    val rotationId: String?,
    val week: Int?,
    val entries: List<MealEntryDto>,
)

internal fun MealRotationRecord.toSummaryDto() =
    RotationSummaryDto(id!!.toString(), name, weekCount.toInt(), startsOn.toString(), endsOn?.toString())

internal fun MealRotationEntryRecord.toDto() =
    MealEntryDto(id!!.toString(), kind.literal, recipeId?.toString(), servings?.toQuantity()?.toString(), productId?.toString(), qty?.toQuantity()?.toString(), unitId?.toString(), note)

internal fun MealOverrideEntryRecord.toDto() =
    MealEntryDto(id!!.toString(), kind.literal, recipeId?.toString(), servings?.toQuantity()?.toString(), productId?.toString(), qty?.toQuantity()?.toString(), unitId?.toString(), note)
