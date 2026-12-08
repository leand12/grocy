package io.github.leand12.grocy.shopping

import io.github.leand12.grocy.catalog.toMoney
import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.tables.records.ShoppingListItemRecord
import io.github.leand12.grocy.db.tables.records.ShoppingListRecord
import kotlinx.serialization.json.Json
import org.jooq.JSONB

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
