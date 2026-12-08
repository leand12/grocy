package io.github.leand12.grocy.catalog

import kotlinx.serialization.Serializable

// Quantidades em texto decimal e na unidade base do produto (g, ml ou un). Enums pelo valor da base de dados.

@Serializable
data class NamedItemDto(val id: String, val name: String, val sortOrder: Int)

@Serializable
data class NamedItemInput(val name: String, val sortOrder: Int = 0)

/** Quantidades e fatores vão como texto decimal para não passarem por vírgula flutuante. */
@Serializable
data class UnitDto(
    val id: String,
    val code: String?,
    val name: String,
    val namePlural: String?,
    val abbreviation: String?,
    val dimension: String?,
    val toBase: String?,
    val isBase: Boolean,
    val isSystem: Boolean,
    val sortOrder: Int,
)

/** Sem dimensão nem fator, é uma unidade de embalagem (pacote, lata), que só converte via conversões do produto. */
@Serializable
data class UnitInput(
    val name: String,
    val namePlural: String? = null,
    val abbreviation: String? = null,
    val dimension: String? = null,
    val toBase: String? = null,
    val sortOrder: Int = 0,
)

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
