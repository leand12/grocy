package io.github.leand12.grocy.catalog

import kotlinx.serialization.Serializable

// Quantidades em texto decimal e na unidade base do produto (g, ml ou un). Enums pelo valor da base de dados.

/**
 * Uma localização, uma loja ou uma refeição do dia. `storage` é só das localizações: o tipo de armazenamento
 * (docs/modelo-de-dados.md, Armazenamento). Numa localização, NULL é `ambient`, também nas guardadas no
 * telemóvel antes de haver tipos.
 */
@Serializable
data class NamedItemDto(val id: String, val name: String, val sortOrder: Int, val storage: String? = null)

/** Substitui todos os campos; numa localização, `storage` NULL é `ambient`, e nas outras listas ignora-se. */
@Serializable
data class NamedItemInput(val name: String, val sortOrder: Int = 0, val storage: String? = null)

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
 * é NULL, porque usa a do pai. Um produto sem pai tem sempre [profileKey]; numa variedade, NULL segue o pai.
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
    val imageId: String?,
    val archived: Boolean,
    val profileKey: String? = null,
    val basicKey: String? = null,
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
 * No PUT, as regras substituem as que havia, e um campo em falta volta ao valor por omissão. Só o perfil de
 * um produto sem pai nunca fica vazio: sem [profileKey], ao criar copia-se a sugestão da categoria, e ao
 * editar fica o que tinha (docs/catalogo.md, Conservação).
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
    val dueRules: List<DueRuleInput> = emptyList(),
    val locationRules: List<LocationRuleInput> = emptyList(),
    val profileKey: String? = null,
    /** Apenas na criação. Mudar o nome ou o perfil mantém a referência original. */
    val basicKey: String? = null,
)

@Serializable
data class ArchivedRequest(val archived: Boolean)

/** Um [profileKey] explícito substitui o perfil e as regras do produto (docs/catalogo.md, Códigos de barras). */
@Serializable
data class BarcodeDto(
    val id: String,
    val productId: String,
    val code: String,
    val brand: String?,
    val label: String?,
    val packQty: String?,
    val imageId: String?,
    val profileKey: String? = null,
    val afterOpenHours: Int? = null,
    val afterThawHours: Int? = null,
    /** Conteúdo de cada unidade que se abre separadamente, na unidade base do alimento. */
    val openingQty: String? = null,
)

/** Substitui todos os campos do código: um campo em falta fica vazio. */
@Serializable
data class BarcodeInput(
    val code: String,
    val brand: String? = null,
    val label: String? = null,
    val packQty: String? = null,
    val profileKey: String? = null,
    val afterOpenHours: Int? = null,
    val afterThawHours: Int? = null,
    val openingQty: String? = null,
)

@Serializable
data class BarcodeLookupDto(val barcode: BarcodeDto, val product: ProductDto)

/**
 * Uma categoria da árvore (docs/catalogo.md, Categorias), tal como vem no pull: `parentId` é NULL numa
 * raiz. `dimension`, `displayUnitId`, `stockMode` e `profileKey` são só sugestões para um
 * produto novo.
 */
@Serializable
data class CategoryDto(
    val id: String,
    val name: String,
    val sortOrder: Int,
    val parentId: String?,
    val dimension: String?,
    val displayUnitId: String?,
    val stockMode: String?,
    val profileKey: String? = null,
)

/** Representação completa: um campo em falta fica vazio. */
@Serializable
data class CategoryInput(
    val name: String,
    val sortOrder: Int = 0,
    val parentId: String? = null,
    val dimension: String? = null,
    val displayUnitId: String? = null,
    val stockMode: String? = null,
    val profileKey: String? = null,
)

/** Lembrete em dias. NULL desliga o lembrete herdado (docs/catalogo.md, Valores herdados). */
@Serializable
data class DueRuleInput(val event: String, val days: Int?)

/** Localização preferida para o evento. NULL dispensa a preferência herdada. */
@Serializable
data class LocationRuleInput(val event: String, val locationId: String?)

/** Uma regra de validade no pull. Só os produtos têm regras. */
@Serializable
data class DueRuleDto(val id: String, val productId: String, val event: String, val days: Int?)

/** Uma regra de localização no pull. */
@Serializable
data class LocationRuleDto(val id: String, val productId: String, val event: String, val locationId: String?)

/** `unitQty × unidade = baseQty × unidade base`: "1 pacote = 500 g" é unitQty "1" e baseQty "500". */
@Serializable
data class ProductUnitDto(val unitId: String, val unitQty: String, val baseQty: String)

@Serializable
data class ProductUnitInput(val unitQty: String, val baseQty: String)
