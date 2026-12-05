package io.github.leand12.grocy.recipes

import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.tables.records.RecipeIngredientRecord
import io.github.leand12.grocy.db.tables.records.RecipeRecord
import kotlinx.serialization.Serializable

// Quantidades em texto decimal e na unidade base do produto; `unitId` é a unidade em que foi escrita.
// Num pedido, `qty` vem na unidade `unitId` (por omissão, a base). Sem `qty`, o ingrediente é q.b.

@Serializable
data class RecipeSummaryDto(
    val id: String,
    val name: String,
    val servings: String,
    val prepMinutes: Int?,
    val imageId: String?,
    val archived: Boolean,
)

@Serializable
data class RecipeDto(
    val id: String,
    val name: String,
    val instructions: String?,
    val servings: String,
    val prepMinutes: Int?,
    val sourceUrl: String?,
    val imageId: String?,
    val archived: Boolean,
    val ingredients: List<IngredientDto>,
)

@Serializable
data class IngredientDto(
    val id: String,
    val productId: String,
    val qty: String?,
    val unitId: String?,
    val section: String?,
    val note: String?,
    val stockRule: String,
)

/** Representação completa: no PUT, um campo em falta volta ao valor por omissão, e os ingredientes são substituídos. */
@Serializable
data class RecipeInput(
    val name: String,
    val instructions: String? = null,
    val servings: String = "1",
    val prepMinutes: Int? = null,
    val sourceUrl: String? = null,
    val ingredients: List<IngredientInput> = emptyList(),
)

@Serializable
data class IngredientInput(
    val productId: String,
    val qty: String? = null,
    val unitId: String? = null,
    val section: String? = null,
    val note: String? = null,
    val stockRule: String = "consume",
)

/**
 * Para N porções, cada ingrediente com o que é preciso (`needed`, NULL se for q.b.), o que há
 * (`inStock`, NULL num produto por presença) e se chega.
 */
@Serializable
data class RecipeAvailabilityDto(val servings: String, val allAvailable: Boolean, val ingredients: List<IngredientAvailabilityDto>)

@Serializable
data class IngredientAvailabilityDto(
    val ingredientId: String,
    val productId: String,
    val stockRule: String,
    val needed: String?,
    val inStock: String?,
    val enough: Boolean,
)

// O jOOQ marca como anuláveis as colunas NOT NULL com valor por omissão; lidas da base vêm sempre preenchidas.
internal fun RecipeRecord.toSummaryDto() = RecipeSummaryDto(
    id = id!!.toString(),
    name = name,
    servings = servings!!.toQuantity().toString(),
    prepMinutes = prepMinutes,
    imageId = imageId?.toString(),
    archived = archivedAt != null,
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
