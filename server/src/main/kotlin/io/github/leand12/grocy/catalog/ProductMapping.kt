package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.enums.DueEvent
import io.github.leand12.grocy.db.enums.StockMode
import io.github.leand12.grocy.db.enums.UnitDimension
import io.github.leand12.grocy.db.tables.records.ProductBarcodeRecord
import io.github.leand12.grocy.db.tables.records.ProductRecord
import io.github.leand12.grocy.db.tables.records.ProductUnitRecord
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.db.tables.references.PRODUCT_BARCODE
import io.github.leand12.grocy.parseLiteral
import io.github.leand12.grocy.parsePositiveQuantity
import io.github.leand12.grocy.parseUuid
import io.github.leand12.grocy.units.Quantity
import io.ktor.http.HttpStatusCode
import org.jooq.Field
import java.util.UUID

internal class ProductValues(
    val name: String,
    val description: String?,
    val categoryId: UUID?,
    val parentId: UUID?,
    val dimension: UnitDimension,
    val stockMode: StockMode,
    val displayUnitId: UUID,
    val minStock: Quantity?,
    val keepInStock: Boolean,
    val rules: Map<DueEvent, Int?>,
    val profileKey: String?,
) {
    fun columns(effectiveProfileKey: String?): Map<Field<*>, Any?> = mapOf(
        PRODUCT.NAME to name,
        PRODUCT.DESCRIPTION to description,
        PRODUCT.CATEGORY_ID to categoryId,
        PRODUCT.PARENT_ID to parentId,
        PRODUCT.DIMENSION to dimension,
        PRODUCT.STOCK_MODE to stockMode,
        PRODUCT.DISPLAY_UNIT_ID to displayUnitId,
        PRODUCT.MIN_STOCK to minStock?.toBigDecimal(),
        PRODUCT.KEEP_IN_STOCK to keepInStock,
        PRODUCT.PROFILE_KEY to effectiveProfileKey,
    )
}

internal fun ProductInput.toValues(): ProductValues {
    val stockMode = parseLiteral<StockMode>("stockMode", stockMode)
    val minStock = minStock?.let { parsePositiveQuantity("minStock", it) }
    if (stockMode == StockMode.presence && minStock != null) {
        throw ApiException(HttpStatusCode.BadRequest, "invalid_min_stock", "Um produto por presença não tem stock mínimo: usa keepInStock")
    }
    if (stockMode == StockMode.quantity && keepInStock) {
        throw ApiException(HttpStatusCode.BadRequest, "invalid_keep_in_stock", "keepInStock é para produtos por presença: usa minStock")
    }
    val parentId = parentId?.let { parseUuid("parentId", it) }
    val categoryId = categoryId?.let { parseUuid("categoryId", it) }
    if (parentId != null && categoryId != null) {
        throw ApiException(HttpStatusCode.BadRequest, "invalid_category", "Uma variedade não tem categoria: usa a do pai")
    }
    return ProductValues(
        name = validName(name, maxLength = 200),
        description = description?.trim()?.ifEmpty { null },
        categoryId = categoryId,
        parentId = parentId,
        dimension = parseLiteral("dimension", dimension),
        stockMode = stockMode,
        displayUnitId = parseUuid("displayUnitId", displayUnitId),
        minStock = minStock,
        keepInStock = keepInStock,
        rules = parseRules(dueRules),
        profileKey = validatedProfile(profileKey),
    )
}

internal class BarcodeValues(
    val code: String,
    val brand: String?,
    val label: String?,
    val packQty: Quantity?,
    val profileKey: String?,
    val afterOpenHours: Int?,
    val afterThawHours: Int?,
    val openingQty: Quantity?,
) {
    init {
        if (afterOpenHours != null && afterOpenHours <= 0 || afterThawHours != null && afterThawHours <= 0) {
            throw ApiException(HttpStatusCode.BadRequest, "invalid_rule", "Os prazos em horas têm de ser positivos")
        }
        if (openingQty != null && (packQty == null || packQty % openingQty != Quantity.ZERO)) {
            throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "A embalagem tem de conter um número inteiro de unidades de abertura")
        }
    }

    fun columns(): Map<Field<*>, Any?> = mapOf(
        PRODUCT_BARCODE.CODE to code,
        PRODUCT_BARCODE.BRAND to brand,
        PRODUCT_BARCODE.LABEL to label,
        PRODUCT_BARCODE.PACK_QTY to packQty?.toBigDecimal(),
        PRODUCT_BARCODE.PROFILE_KEY to profileKey,
        PRODUCT_BARCODE.AFTER_OPEN_HOURS to afterOpenHours,
        PRODUCT_BARCODE.AFTER_THAW_HOURS to afterThawHours,
        PRODUCT_BARCODE.OPENING_QTY to openingQty?.toBigDecimal(),
    )
}

private val barcodePattern = Regex("""^\S{1,64}$""")

internal fun normalizeBarcode(code: String): String = code.trim().also {
    if (!barcodePattern.matches(it)) {
        throw ApiException(HttpStatusCode.BadRequest, "invalid_barcode", "O código de barras tem de ter 1 a 64 caracteres, sem espaços")
    }
}

internal fun BarcodeInput.toValues() = BarcodeValues(
    code = normalizeBarcode(code),
    brand = brand?.trim()?.ifEmpty { null },
    label = label?.trim()?.ifEmpty { null },
    packQty = packQty?.let { parsePositiveQuantity("packQty", it) },
    profileKey = validatedProfile(profileKey),
    afterOpenHours = afterOpenHours,
    afterThawHours = afterThawHours,
    openingQty = openingQty?.let { parsePositiveQuantity("openingQty", it) },
)

// O jOOQ marca como anuláveis as colunas NOT NULL com valor por omissão; lidas da base vêm sempre preenchidas.
internal fun ProductRecord.toDto() = ProductDto(
    id = id!!.toString(),
    name = name,
    description = description,
    categoryId = categoryId?.toString(),
    parentId = parentId?.toString(),
    dimension = dimension.literal,
    stockMode = stockMode!!.literal,
    displayUnitId = displayUnitId.toString(),
    minStock = minStock?.toQuantity()?.toString(),
    keepInStock = keepInStock!!,
    imageId = imageId?.toString(),
    archived = archivedAt != null,
    profileKey = profileKey,
    basicKey = basicKey,
)

internal fun ProductBarcodeRecord.toDto() = BarcodeDto(
    id = id!!.toString(),
    productId = productId.toString(),
    code = code,
    brand = brand,
    label = label,
    packQty = packQty?.toQuantity()?.toString(),
    imageId = imageId?.toString(),
    profileKey = profileKey,
    afterOpenHours = afterOpenHours,
    afterThawHours = afterThawHours,
    openingQty = openingQty?.toQuantity()?.toString(),
)

internal fun ProductUnitRecord.toDto() = ProductUnitDto(unitId.toString(), unitQty.toQuantity().toString(), baseQty.toQuantity().toString())
