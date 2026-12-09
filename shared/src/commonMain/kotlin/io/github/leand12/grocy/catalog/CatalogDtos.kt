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

/**
 * `parentId` torna o produto uma variedade (docs/catalogo.md, Variedades); numa variedade, `categoryId`
 * é NULL, porque usa a do pai. `dueKind` a NULL herda; a validade e a localização estão nas regras.
 */
@Serializable
data class ProductDto(
    val id: String,
    val name: String,
    val description: String?,
    val categoryId: String?,
    val parentId: String?,
    val dimension: String,
    val stockMode: String,
    val displayUnitId: String,
    val minStock: String?,
    val keepInStock: Boolean,
    val dueKind: String?,
    val imageId: String?,
    val favoriteBarcodeId: String?,
    val archived: Boolean,
)

/** O produto com os códigos, as conversões próprias e as regras próprias (sem as herdadas). */
@Serializable
data class ProductDetailDto(
    val product: ProductDto,
    val barcodes: List<BarcodeDto>,
    val units: List<ProductUnitDto>,
    val dueRules: List<DueRuleInput>,
    val locationRules: List<LocationRuleInput>,
)

/**
 * Representação completa: no PUT, um campo em falta volta ao valor por omissão, e as regras que vêm
 * substituem as que havia (um evento que não vem herda).
 */
@Serializable
data class ProductInput(
    val name: String,
    val description: String? = null,
    val categoryId: String? = null,
    val parentId: String? = null,
    val dimension: String,
    val stockMode: String = "quantity",
    val displayUnitId: String,
    val minStock: String? = null,
    val keepInStock: Boolean = false,
    val dueKind: String? = null,
    val dueRules: List<DueRuleInput> = emptyList(),
    val locationRules: List<LocationRuleInput> = emptyList(),
    val favoriteBarcodeId: String? = null,
)

@Serializable
data class ArchivedRequest(val archived: Boolean)

/**
 * `frozen`: a embalagem vem congelada, e o lote comprado com ela entra congelado. Tem valor por omissão porque o
 * telemóvel guarda códigos de antes de haver congelado.
 */
@Serializable
data class BarcodeDto(
    val id: String,
    val productId: String,
    val code: String,
    val brand: String?,
    val label: String?,
    val packQty: String?,
    val imageId: String?,
    val frozen: Boolean = false,
)

/** Substitui todos os campos, `frozen` incluído (docs/catalogo.md, Códigos de barras). */
@Serializable
data class BarcodeInput(
    val code: String,
    val brand: String? = null,
    val label: String? = null,
    val packQty: String? = null,
    val frozen: Boolean = false,
)

@Serializable
data class BarcodeLookupDto(val barcode: BarcodeDto, val product: ProductDto)

/**
 * Uma categoria da árvore (docs/catalogo.md, Categorias), tal como vem no pull: `parentId` é NULL numa
 * raiz. `dueKind` a NULL herda; `dimension`, `displayUnitId` e `stockMode` são só sugestões para um
 * produto novo. As regras vêm à parte, como as dos produtos.
 */
@Serializable
data class CategoryDto(
    val id: String,
    val name: String,
    val sortOrder: Int,
    val parentId: String?,
    val dueKind: String?,
    val dimension: String?,
    val displayUnitId: String?,
    val stockMode: String?,
)

/** A categoria com as suas regras, nas respostas da API. */
@Serializable
data class CategoryDetailDto(val category: CategoryDto, val dueRules: List<DueRuleInput>, val locationRules: List<LocationRuleInput>)

/** Representação completa: as regras que vêm substituem as que havia, e um evento que não vem herda. */
@Serializable
data class CategoryInput(
    val name: String,
    val sortOrder: Int = 0,
    val parentId: String? = null,
    val dueKind: String? = null,
    val dimension: String? = null,
    val displayUnitId: String? = null,
    val stockMode: String? = null,
    val dueRules: List<DueRuleInput> = emptyList(),
    val locationRules: List<LocationRuleInput> = emptyList(),
)

/** A validade de um evento (docs/catalogo.md, Valores herdados): `days` a NULL quer dizer "sem validade". */
@Serializable
data class DueRuleInput(val event: String, val days: Int?)

/** A localização de um evento: `locationId` a NULL quer dizer "sem localização" (comprar) ou "fica onde está" (abrir). */
@Serializable
data class LocationRuleInput(val event: String, val locationId: String?)

/** Uma regra de validade no pull: tem um só dono, o produto ou a categoria. */
@Serializable
data class DueRuleDto(val id: String, val productId: String?, val categoryId: String?, val event: String, val days: Int?)

/** Uma regra de localização no pull. */
@Serializable
data class LocationRuleDto(val id: String, val productId: String?, val categoryId: String?, val event: String, val locationId: String?)

/** `unitQty × unidade = baseQty × unidade base`: "1 pacote = 500 g" é unitQty "1" e baseQty "500". */
@Serializable
data class ProductUnitDto(val unitId: String, val unitQty: String, val baseQty: String)

@Serializable
data class ProductUnitInput(val unitQty: String, val baseQty: String)
