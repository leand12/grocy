package io.github.leand12.grocy.shopping

import kotlinx.serialization.Serializable

// Para escrever, as listas e os itens não têm DTO de entrada: o corpo é um objeto JSON só com os
// campos que mudam, porque um campo em falta não é o mesmo que um campo a null (no servidor, ver Changes.kt).

/** `fieldClock`: o HLC da última alteração de cada grupo de campos. */
@Serializable
data class ShoppingListDto(
    val id: String,
    val name: String,
    val storeId: String?,
    val sortOrder: Int,
    val version: Long,
    val fieldClock: Map<String, String>,
)

/** Quantidade na unidade base do produto; `unitId` é a unidade em que foi escrita. */
@Serializable
data class ShoppingListItemDto(
    val id: String,
    val listId: String,
    val productId: String?,
    val freeText: String?,
    val qty: String?,
    val unitId: String?,
    val note: String?,
    val source: String,
    val inCart: Boolean,
    val cartedAt: String?,
    val cartedBy: String?,
    val barcodeId: String?,
    val price: String?,
    val pricePerQty: String?,
    val appliedBatchId: String?,
    val createdBy: String?,
    val createdAt: String,
    val version: Long,
    val fieldClock: Map<String, String>,
)

/** `until` é o último dia do horizonte (inclusive); sem ele, são os próximos 7 dias. */
@Serializable
data class RefreshInput(val listId: String, val until: String? = null)

@Serializable
data class RefreshResultDto(val until: String, val created: Int, val updated: Int, val deleted: Int, val lines: List<MissingLineDto>)

/**
 * Um produto que falta. Por quantidade: `missing` é o que o stock não cobre, `covered` o que a lista
 * já cobre e `toBuy` o que fica no item automático, arredondado a embalagens. Por presença, os três
 * são NULL. `itemId` é o item automático, se houver.
 */
@Serializable
data class MissingLineDto(val productId: String, val missing: String?, val covered: String?, val toBuy: String?, val itemId: String?)
