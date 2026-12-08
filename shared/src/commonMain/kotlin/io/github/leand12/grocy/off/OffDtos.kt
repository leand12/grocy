package io.github.leand12.grocy.off

import kotlinx.serialization.Serializable

/** Uma sugestão para um código que a casa ainda não conhece; `packQty` vem na unidade base de `dimension`. */
@Serializable
data class OffSuggestionDto(
    val code: String,
    val name: String?,
    val brand: String?,
    val quantity: String?,
    val dimension: String?,
    val packQty: String?,
    val imageUrl: String?,
)
