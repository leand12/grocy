package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.enums.DueKind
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
import kotlinx.serialization.Serializable
import org.jooq.Field
import java.util.UUID

// Quantidades em texto decimal e na unidade base do produto (g, ml ou un). Enums pelo valor da base de dados.

@Serializable
data class ProductDto(
    val id: String,
    val name: String,
    val description: String?,
    val categoryId: String?,
    val dimension: String,
    val stockMode: String,
    val displayUnitId: String,
    val defaultLocationId: String?,
    val minStock: String?,
    val keepInStock: Boolean,
    val dueKind: String,
    val defaultDueDays: Int?,
    val defaultDueDaysAfterOpen: Int?,
    val imageId: String?,
    val favoriteBarcodeId: String?,
    val archived: Boolean,
)

@Serializable
data class ProductDetailDto(val product: ProductDto, val barcodes: List<BarcodeDto>, val units: List<ProductUnitDto>)

/** Representação completa: no PUT, um campo em falta volta ao valor por omissão. */
@Serializable
data class ProductInput(
    val name: String,
    val description: String? = null,
    val categoryId: String? = null,
    val dimension: String,
    val stockMode: String = "quantity",
    val displayUnitId: String,
    val defaultLocationId: String? = null,
    val minStock: String? = null,
    val keepInStock: Boolean = false,
    val dueKind: String = "best_before",
    val defaultDueDays: Int? = null,
    val defaultDueDaysAfterOpen: Int? = null,
    val favoriteBarcodeId: String? = null,
)

@Serializable
data class ArchivedRequest(val archived: Boolean)

@Serializable
data class BarcodeDto(
    val id: String,
    val productId: String,
    val code: String,
    val brand: String?,
    val label: String?,
    val packQty: String?,
    val imageId: String?,
)

@Serializable
data class BarcodeInput(val code: String, val brand: String? = null, val label: String? = null, val packQty: String? = null)

@Serializable
data class BarcodeLookupDto(val barcode: BarcodeDto, val product: ProductDto)

/** `unitQty × unidade = baseQty × unidade base`: "1 pacote = 500 g" é unitQty "1" e baseQty "500". */
@Serializable
data class ProductUnitDto(val unitId: String, val unitQty: String, val baseQty: String)

@Serializable
data class ProductUnitInput(val unitQty: String, val baseQty: String)

internal class ProductValues(
    val name: String,
    val description: String?,
    val categoryId: UUID?,
    val dimension: UnitDimension,
    val stockMode: StockMode,
    val displayUnitId: UUID,
    val defaultLocationId: UUID?,
    val minStock: Quantity?,
    val keepInStock: Boolean,
    val dueKind: DueKind,
    val defaultDueDays: Int?,
    val defaultDueDaysAfterOpen: Int?,
    val favoriteBarcodeId: UUID?,
) {
    fun columns(): Map<Field<*>, Any?> = mapOf(
        PRODUCT.NAME to name,
        PRODUCT.DESCRIPTION to description,
        PRODUCT.CATEGORY_ID to categoryId,
        PRODUCT.DIMENSION to dimension,
        PRODUCT.STOCK_MODE to stockMode,
        PRODUCT.DISPLAY_UNIT_ID to displayUnitId,
        PRODUCT.DEFAULT_LOCATION_ID to defaultLocationId,
        PRODUCT.MIN_STOCK to minStock?.toBigDecimal(),
        PRODUCT.KEEP_IN_STOCK to keepInStock,
        PRODUCT.DUE_KIND to dueKind,
        PRODUCT.DEFAULT_DUE_DAYS to defaultDueDays,
        PRODUCT.DEFAULT_DUE_DAYS_AFTER_OPEN to defaultDueDaysAfterOpen,
        PRODUCT.FAVORITE_BARCODE_ID to favoriteBarcodeId,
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
    if ((defaultDueDays ?: 0) < 0 || (defaultDueDaysAfterOpen ?: 0) < 0) {
        throw ApiException(HttpStatusCode.BadRequest, "invalid_value", "Os dias de validade não podem ser negativos")
    }
    return ProductValues(
        name = validName(name, maxLength = 200),
        description = description?.trim()?.ifEmpty { null },
        categoryId = categoryId?.let { parseUuid("categoryId", it) },
        dimension = parseLiteral("dimension", dimension),
        stockMode = stockMode,
        displayUnitId = parseUuid("displayUnitId", displayUnitId),
        defaultLocationId = defaultLocationId?.let { parseUuid("defaultLocationId", it) },
        minStock = minStock,
        keepInStock = keepInStock,
        dueKind = parseLiteral("dueKind", dueKind),
        defaultDueDays = defaultDueDays,
        defaultDueDaysAfterOpen = defaultDueDaysAfterOpen,
        favoriteBarcodeId = favoriteBarcodeId?.let { parseUuid("favoriteBarcodeId", it) },
    )
}

internal class BarcodeValues(val code: String, val brand: String?, val label: String?, val packQty: Quantity?) {
    fun columns(): Map<Field<*>, Any?> = mapOf(
        PRODUCT_BARCODE.CODE to code,
        PRODUCT_BARCODE.BRAND to brand,
        PRODUCT_BARCODE.LABEL to label,
        PRODUCT_BARCODE.PACK_QTY to packQty?.toBigDecimal(),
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
)

// O jOOQ marca como anuláveis as colunas NOT NULL com valor por omissão; lidas da base vêm sempre preenchidas.
internal fun ProductRecord.toDto() = ProductDto(
    id = id!!.toString(),
    name = name,
    description = description,
    categoryId = categoryId?.toString(),
    dimension = dimension.literal,
    stockMode = stockMode!!.literal,
    displayUnitId = displayUnitId.toString(),
    defaultLocationId = defaultLocationId?.toString(),
    minStock = minStock?.toQuantity()?.toString(),
    keepInStock = keepInStock!!,
    dueKind = dueKind!!.literal,
    defaultDueDays = defaultDueDays,
    defaultDueDaysAfterOpen = defaultDueDaysAfterOpen,
    imageId = imageId?.toString(),
    favoriteBarcodeId = favoriteBarcodeId?.toString(),
    archived = archivedAt != null,
)

internal fun ProductBarcodeRecord.toDto() = BarcodeDto(
    id = id!!.toString(),
    productId = productId.toString(),
    code = code,
    brand = brand,
    label = label,
    packQty = packQty?.toQuantity()?.toString(),
    imageId = imageId?.toString(),
)

internal fun ProductUnitRecord.toDto() = ProductUnitDto(unitId.toString(), unitQty.toQuantity().toString(), baseQty.toQuantity().toString())
