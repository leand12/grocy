package io.github.leand12.grocy.sync

import io.github.leand12.grocy.auth.UserDto
import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.CategoryDto
import io.github.leand12.grocy.catalog.DueRuleDto
import io.github.leand12.grocy.catalog.LocationRuleDto
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.settings.SettingsDto
import io.github.leand12.grocy.shopping.ShoppingListDto
import io.github.leand12.grocy.shopping.ShoppingListItemDto
import io.github.leand12.grocy.stock.LotDto
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * As linhas que mudaram depois de `since` e o que foi apagado, tudo do mesmo snapshot. O telemóvel
 * guarda `head` como cursor. Com `full`, vem tudo, e o telemóvel substitui o que tem. As definições
 * da casa não têm versão: vêm sempre inteiras.
 */
@Serializable
data class SyncChangesDto(
    val head: Long,
    val full: Boolean,
    val users: List<UserDto>,
    val units: List<UnitDto>,
    val categories: List<CategoryDto>,
    val locations: List<NamedItemDto>,
    val stores: List<NamedItemDto>,
    val products: List<ProductDto>,
    val productUnits: List<SyncProductUnitDto>,
    val barcodes: List<BarcodeDto>,
    val dueRules: List<DueRuleDto>,
    val locationRules: List<LocationRuleDto>,
    val lots: List<LotDto>,
    val shoppingLists: List<ShoppingListDto>,
    val shoppingListItems: List<ShoppingListItemDto>,
    val settings: SettingsDto,
    val deleted: List<DeletedDto>,
)

/** Uma conversão de produto, com os ids de que o telemóvel precisa para a guardar e apagar. */
@Serializable
data class SyncProductUnitDto(val id: String, val productId: String, val unitId: String, val unitQty: String, val baseQty: String)

/** `entity` é o nome da tabela de onde apagar. */
@Serializable
data class DeletedDto(val entity: String, val id: String)

/**
 * Uma alteração feita no telemóvel, tal como ficou na outbox. `fields` traz só os campos que mudam,
 * por grupos inteiros; `delete` apaga, e ganha a qualquer edição.
 */
@Serializable
data class SyncOp(
    val opId: String,
    val entity: String,
    val id: String,
    val hlc: String,
    val delete: Boolean = false,
    val fields: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class PushInput(val ops: List<SyncOp>)

/** As ops recusadas não voltam a ser tentadas: o telemóvel tira-as da outbox e o pull repõe o estado do servidor. */
@Serializable
data class PushResultDto(val rejected: List<RejectedOpDto>)

@Serializable
data class RejectedOpDto(val opId: String, val code: String, val message: String)
