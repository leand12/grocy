package io.github.leand12.grocy.shopping

import io.github.leand12.grocy.catalog.toMoney
import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.tables.records.ShoppingListItemRecord
import io.github.leand12.grocy.db.tables.records.ShoppingListRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jooq.JSONB

// Para escrever, as listas e os itens não têm DTO de entrada: o corpo é um objeto JSON só com os
// campos que mudam, porque um campo em falta não é o mesmo que um campo a null (ver Changes.kt).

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

internal fun JSONB?.toClock(): Map<String, String> = this?.let { Json.decodeFromString<Map<String, String>>(it.data()) }.orEmpty()

internal fun Map<String, String>.toJsonb(): JSONB = JSONB.valueOf(Json.encodeToString(this))

// O jOOQ marca como anuláveis as colunas NOT NULL com valor por omissão; lidas da base vêm sempre preenchidas.
internal fun ShoppingListRecord.toDto() = ShoppingListDto(
    id = id!!.toString(),
    name = name,
    storeId = storeId?.toString(),
    sortOrder = sortOrder!!,
    version = version,
    fieldClock = fieldClock.toClock(),
)

internal fun ShoppingListItemRecord.toDto() = ShoppingListItemDto(
    id = id!!.toString(),
    listId = listId.toString(),
    productId = productId?.toString(),
    freeText = freeText,
    qty = qty?.toQuantity()?.toString(),
    unitId = unitId?.toString(),
    note = note,
    source = source!!.literal,
    inCart = inCart!!,
    cartedAt = cartedAt?.toString(),
    cartedBy = cartedBy?.toString(),
    barcodeId = barcodeId?.toString(),
    price = price?.toMoney()?.toString(),
    pricePerQty = pricePerQty?.toQuantity()?.toString(),
    appliedBatchId = appliedBatchId?.toString(),
    createdBy = createdBy?.toString(),
    createdAt = createdAt!!.toString(),
    version = version,
    fieldClock = fieldClock.toClock(),
)
