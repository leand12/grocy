package io.github.leand12.grocy.recipes

import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.tables.records.RecipeIngredientRecord
import io.github.leand12.grocy.db.tables.records.RecipeRecord

// O jOOQ marca como anuláveis as colunas NOT NULL com valor por omissão; lidas da base vêm sempre preenchidas.
internal fun RecipeRecord.toSummaryDto(missing: Int) = RecipeSummaryDto(
    id = id!!.toString(),
    name = name,
    servings = servings!!.toQuantity().toString(),
    prepMinutes = prepMinutes,
    imageId = imageId?.toString(),
    archived = archivedAt != null,
    missing = missing,
    categoryId = categoryId?.toString(),
)

internal fun RecipeRecord.toDto(ingredients: List<RecipeIngredientRecord>) = RecipeDto(
    id = id!!.toString(),
    name = name,
    instructions = instructions,
    servings = servings!!.toQuantity().toString(),
    prepMinutes = prepMinutes,
    sourceUrl = sourceUrl,
    imageId = imageId?.toString(),
    archived = archivedAt != null,
    ingredients = ingredients.map { it.toDto() },
    categoryId = categoryId?.toString(),
)

internal fun RecipeIngredientRecord.toDto() = IngredientDto(
    id = id!!.toString(),
    productId = productId.toString(),
    qty = qty?.toQuantity()?.toString(),
    unitId = unitId?.toString(),
    section = section,
    note = note,
    stockRule = stockRule!!.literal,
)
