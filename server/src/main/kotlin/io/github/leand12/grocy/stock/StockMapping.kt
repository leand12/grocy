package io.github.leand12.grocy.stock

import io.github.leand12.grocy.catalog.toMoney
import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.tables.records.StockLotRecord

internal fun StockLotRecord.toDto() = LotDto(
    id = id!!.toString(),
    productId = productId.toString(),
    locationId = locationId?.toString(),
    qty = qty?.toQuantity()?.toString(),
    dueDate = dueDate?.toString(),
    openedOn = openedOn?.toString(),
    purchasedOn = purchasedOn?.toString(),
    storeId = storeId?.toString(),
    barcodeId = barcodeId?.toString(),
    price = price?.toMoney()?.toString(),
    pricePerQty = pricePerQty?.toQuantity()?.toString(),
    sourceLotId = sourceLotId?.toString(),
    note = note,
    frozenOn = frozenOn?.toString(),
)
