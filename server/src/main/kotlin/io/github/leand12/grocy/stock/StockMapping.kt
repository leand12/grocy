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
    preservation = LotPreservation(
        profileKey = profileKey,
        labelDate = labelDate?.toString(),
        labelKind = labelKind?.literal ?: labelDate?.let { "unknown" },
        labelPrecision = labelPrecision,
        labelActive = labelActive != false,
        legacyOn = legacyOn?.toString(),
        dateSkipped = dateSkipped == true,
        reviewOn = reviewOn?.toString(),
        priorityOpenReviewOn = if (priorityOpenReview == true && reviewOn != null) openReviewDate()?.toString() else null,
        dueReason = dueReason,
        openedAt = openedAt?.toInstant()?.toString(),
        openingUnknown = openingUnknown == true,
        frozenAt = frozenAt?.toInstant()?.toString(),
        thawStartedAt = thawStartedAt?.toInstant()?.toString(),
        thawedAt = thawedAt?.toInstant()?.toString(),
        instructionUntil = instructionUntil?.toInstant()?.toString(),
        issue = preservationIssue,
        requiredStorage = requiredStorage?.literal,
        afterOpenHours = afterOpenHours,
        afterThawHours = afterThawHours,
        openReviewDays = openReviewDays,
        openingQty = openingQty?.toQuantity()?.toString(),
        openStorage = openStorage?.literal,
        openLocationId = openLocationId?.toString(),
    ),
)
