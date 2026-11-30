package io.github.leand12.grocy.plan

import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.enums.MealEntryKind
import io.github.leand12.grocy.db.tables.records.MealOverrideEntryRecord
import io.github.leand12.grocy.db.tables.records.MealRotationEntryRecord
import io.github.leand12.grocy.db.tables.records.MealRotationRecord
import io.github.leand12.grocy.units.Quantity
import java.util.UUID

internal fun MealRotationRecord.toSummaryDto() =
    RotationSummaryDto(id!!.toString(), name, weekCount.toInt(), startsOn.toString(), endsOn?.toString())

/** Uma entrada do plano, venha de uma rotação ou de uma alteração pontual. */
internal class PlannedEntry(
    val id: UUID,
    val kind: MealEntryKind,
    val recipeId: UUID?,
    val servings: Quantity?,
    val productId: UUID?,
    val qty: Quantity?,
    val unitId: UUID?,
    val note: String?,
) {
    fun toDto() = MealEntryDto(
        id.toString(), kind.literal, recipeId?.toString(), servings?.toString(), productId?.toString(), qty?.toString(), unitId?.toString(), note,
    )
}

internal fun MealRotationEntryRecord.toPlanned() =
    PlannedEntry(id!!, kind, recipeId, servings?.toQuantity(), productId, qty?.toQuantity(), unitId, note)

internal fun MealOverrideEntryRecord.toPlanned() =
    PlannedEntry(id!!, kind, recipeId, servings?.toQuantity(), productId, qty?.toQuantity(), unitId, note)

internal fun MealRotationEntryRecord.toDto() = toPlanned().toDto()

internal fun MealOverrideEntryRecord.toDto() = toPlanned().toDto()
