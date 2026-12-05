package io.github.leand12.grocy.stock

import io.github.leand12.grocy.catalog.toMoney
import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.tables.records.StockLotRecord
import kotlinx.serialization.Serializable

// Quantidades em texto decimal e na unidade base do produto; preços em euros, também em texto.
// Datas em ISO 8601 ("2026-11-29"). Num pedido, `qty` vem na unidade `unitId` (por omissão, a base).

/** `qty` NULL quer dizer "há", num produto por presença; 0 é um lote esgotado. */
@Serializable
data class LotDto(
    val id: String,
    val productId: String,
    val locationId: String?,
    val qty: String?,
    val dueDate: String?,
    val openedOn: String?,
    val purchasedOn: String?,
    val storeId: String?,
    val barcodeId: String?,
    val price: String?,
    val pricePerQty: String?,
    val sourceLotId: String?,
    val note: String?,
)

/** Uma variação num lote. `qtyBefore` e `qtyAfter` NULL querem dizer "há". */
@Serializable
data class MovementDto(
    val id: String,
    val lotId: String,
    val productId: String,
    val kind: String,
    val qtyBefore: String?,
    val qtyAfter: String?,
)

/** Uma ação do utilizador: os movimentos pela ordem em que aconteceram e o estado atual dos lotes em que mexeu. */
@Serializable
data class BatchDto(
    val id: String,
    val userId: String?,
    val recipeId: String?,
    val createdAt: String,
    val undoneAt: String?,
    val movements: List<MovementDto>,
    val lots: List<LotDto>,
)

/** Só aparecem produtos com stock. Num produto por presença, `qty` e `openedQty` são NULL. */
@Serializable
data class StockSummaryDto(val productId: String, val qty: String?, val openedQty: String?, val nextDueDate: String?)

@Serializable
data class PurchaseInput(
    val productId: String,
    val qty: String? = null,
    val unitId: String? = null,
    val barcodeId: String? = null,
    val dueDate: String? = null,
    val locationId: String? = null,
    val purchasedOn: String? = null,
    val storeId: String? = null,
    val price: String? = null,
    val pricePerQty: String? = null,
    val note: String? = null,
)

@Serializable
data class ConsumeInput(
    val productId: String,
    val qty: String? = null,
    val unitId: String? = null,
    val lotId: String? = null,
    val locationId: String? = null,
    val spoiled: Boolean = false,
)

@Serializable
data class OpenInput(
    val productId: String,
    val qty: String? = null,
    val unitId: String? = null,
    val lotId: String? = null,
    val locationId: String? = null,
)

@Serializable
data class TransferInput(
    val productId: String,
    val toLocationId: String,
    val qty: String? = null,
    val unitId: String? = null,
    val lotId: String? = null,
    val fromLocationId: String? = null,
)

/** `qty` é o novo total (do produto, ou do lote com `lotId`); num produto por presença, usa-se `present`. */
@Serializable
data class AdjustInput(
    val productId: String,
    val lotId: String? = null,
    val qty: String? = null,
    val unitId: String? = null,
    val present: Boolean? = null,
    val dueDate: String? = null,
    val locationId: String? = null,
    val note: String? = null,
)

/** Representação completa: um campo em falta fica vazio. */
@Serializable
data class LotInput(
    val dueDate: String? = null,
    val purchasedOn: String? = null,
    val storeId: String? = null,
    val barcodeId: String? = null,
    val note: String? = null,
)

@Serializable
data class ApplyInput(val items: List<ItemVersion>)

@Serializable
data class ItemVersion(val id: String, val version: Long)

/** Sem `servings`, cozinha as porções da receita. */
@Serializable
data class CookInput(val servings: String? = null)

/** `batch` é NULL se não havia nada a descontar; `missing` diz o que o stock não tinha. */
@Serializable
data class CookResultDto(val batch: BatchDto?, val missing: List<MissingDto>)

/** Para um produto: quanto a receita pedia e quanto faltava no stock, na unidade base. */
@Serializable
data class MissingDto(val productId: String, val needed: String, val missing: String)

/** `pendingItemIds`: os itens em texto livre, que ficam na lista até serem associados a um produto. */
@Serializable
data class ApplyResultDto(val batch: BatchDto, val pendingItemIds: List<String>)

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
)
