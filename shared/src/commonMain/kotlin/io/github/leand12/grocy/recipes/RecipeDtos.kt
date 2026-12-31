package io.github.leand12.grocy.recipes

import kotlinx.serialization.Serializable

// Quantidades em texto decimal e na unidade base do produto; `unitId` é a unidade em que foi escrita.
// Num pedido, `qty` vem na unidade `unitId` (por omissão, a base). Sem `qty`, o ingrediente é q.b.

/**
 * `missing`: quantos ingredientes não chegam, para as porções da receita (docs/receitas.md, Disponibilidade).
 * `categoryId` é a categoria da receita (`/recipe-categories`), ou NULL.
 */
@Serializable
data class RecipeSummaryDto(
    val id: String,
    val name: String,
    val servings: String,
    val prepMinutes: Int?,
    val imageId: String?,
    val archived: Boolean,
    val missing: Int,
    val categoryId: String? = null,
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
    val categoryId: String? = null,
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
    val categoryId: String? = null,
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
 * Para N porções, cada ingrediente com o que é preciso (`needed`, NULL se for q.b.), o que há para ele
 * (`inStock`, NULL num produto por presença) e se chega. Num ingrediente genérico (um pai), o que há é o
 * da família, depois de servidas as variedades que a receita pede, e `varieties` diz de onde se tira.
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
    val varieties: List<VarietyStockDto>,
)

/** Um produto da família com stock, pela ordem de uso: o primeiro é o que cozinhar gasta primeiro. `inStock` é NULL por presença. */
@Serializable
data class VarietyStockDto(val productId: String, val inStock: String?)
