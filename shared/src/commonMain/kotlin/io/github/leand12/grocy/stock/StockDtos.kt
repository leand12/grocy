package io.github.leand12.grocy.stock

import kotlinx.serialization.Serializable

// Quantidades em texto decimal e na unidade base do produto; preços em euros, também em texto.
// Datas em ISO 8601 ("2026-11-29"). Num pedido, `qty` vem na unidade `unitId` (por omissão, a base).

/**
 * `qty` NULL quer dizer "há", num produto por presença; 0 é um lote esgotado. [storage] é o sítio onde está: `ambient`
 * (a Despensa), `fridge` (o Frigorífico) ou `freezer` (o Congelador).
 */
@Serializable
data class LotDto(
    val id: String,
    val productId: String,
    val storage: String,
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
    val preservation: LotPreservation = LotPreservation(),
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

/**
 * Só aparecem produtos com stock. `frozenQty` é a dos lotes no Congelador. Num produto por presença, `qty`,
 * `openedQty` e `frozenQty` são NULL.
 */
@Serializable
data class StockSummaryDto(val productId: String, val qty: String?, val openedQty: String?, val frozenQty: String?, val nextDueDate: String?)

@Serializable
data class PurchaseInput(
    val productId: String,
    val qty: String? = null,
    val unitId: String? = null,
    val barcodeId: String? = null,
    val dueDate: String? = null,
    /** O sítio; sem ele, o que o perfil pede (num perfil sem sítio, `ambient`). */
    val storage: String? = null,
    val purchasedOn: String? = null,
    val storeId: String? = null,
    val price: String? = null,
    val pricePerQty: String? = null,
    val note: String? = null,
    /** auto (ou NULL) usa a sugestão, skip dispensa-a, label indica que dueDate veio do rótulo; uma data só vem com label. */
    val dateMode: String? = null,
    val labelKind: String? = null,
    val labelPrecision: String? = null,
)

@Serializable
data class ConsumeInput(
    val productId: String,
    val qty: String? = null,
    val unitId: String? = null,
    val lotId: String? = null,
    val spoiled: Boolean = false,
)

/**
 * Abrir `qty` (docs/stock.md, Abrir). Com [usedQty], gasta-se logo isso do que se abriu, no mesmo batch: cortar uma
 * cebola e usar um terço é abrir 1 un e gastar 0,333. `unitId` vale para as duas quantidades.
 */
@Serializable
data class OpenInput(
    val productId: String,
    val qty: String? = null,
    val unitId: String? = null,
    val lotId: String? = null,
    val usedQty: String? = null,
    /** Instrução do rótulo em falta, só para a parte aberta deste lote. */
    val afterOpenHours: Int? = null,
)

/** Mudar de sítio (docs/stock.md, Mudar de sítio): [toStorage] é `ambient`, `fridge` ou `freezer`. */
@Serializable
data class TransferInput(
    val productId: String,
    val toStorage: String,
    val qty: String? = null,
    val unitId: String? = null,
    val lotId: String? = null,
    val freezeConfirmed: Boolean = false,
)

/**
 * Diz-se quanto há, e não quanto mudou (docs/stock.md, Acertar o inventário): `qty` é o novo total do produto ou
 * de um lote ([lotId]); [parts] dizem o que há fechado e aberto de cada parte, todas num batch. Num produto por
 * presença, usa-se `present`. `unitId` vale para todas as quantidades.
 */
@Serializable
data class AdjustInput(
    val productId: String,
    val lotId: String? = null,
    val qty: String? = null,
    val unitId: String? = null,
    val present: Boolean? = null,
    val storage: String? = null,
    val note: String? = null,
    val parts: List<AdjustPart> = emptyList(),
)

/**
 * Uma parte do que se acerta: os lotes de um código ([barcodeId]), os sem código ([withoutBarcode]) ou, sem
 * nenhum, todos. [closedQty] e [openedQty] são o que passa a haver fechado e aberto; sem um deles, fica como está.
 */
@Serializable
data class AdjustPart(
    val barcodeId: String? = null,
    val withoutBarcode: Boolean = false,
    val closedQty: String? = null,
    val openedQty: String? = null,
)

/**
 * Representação completa: um campo em falta fica vazio. Sem `productId`, o produto fica o mesmo; com
 * ele, o lote reclassifica-se dentro da família (docs/stock.md, Editar um lote). O preço segue as regras
 * de comprar: sem `pricePerQty`, é do lote como está agora.
 */
@Serializable
data class LotInput(
    val dueDate: String? = null,
    val purchasedOn: String? = null,
    val storeId: String? = null,
    val barcodeId: String? = null,
    val note: String? = null,
    val productId: String? = null,
    val price: String? = null,
    val pricePerQty: String? = null,
    val dateMode: String? = null,
    val labelKind: String? = null,
    val labelPrecision: String? = null,
    val confirmThawed: Boolean = false,
    val openedAt: String? = null,
    /** Só o dia da abertura, num lote aberto sem hora que só tem um lembrete em dias depois de aberto. */
    val openedOn: String? = null,
    val afterOpenHours: Int? = null,
    val afterThawHours: Int? = null,
    val verifyConditions: Boolean = false,
    val skipReview: Boolean? = null,
    val updateInstructions: Boolean = false,
)

@Serializable
data class ApplyInput(val items: List<ItemVersion>)

@Serializable
data class ItemVersion(val id: String, val version: Long)

/**
 * Sem `servings`, cozinha as porções da receita. Com `mealDate` e `slotId` (os dois ou nenhum), cozinha
 * para essa refeição do plano, que fica feita (docs/plano.md, Refeições feitas). `choices` escolhe, para
 * um ingrediente genérico (o pai), de que produto da família tirar (docs/receitas.md, Cozinhar).
 */
@Serializable
data class CookInput(
    val servings: String? = null,
    val mealDate: String? = null,
    val slotId: String? = null,
    val choices: Map<String, String> = emptyMap(),
)

/** `batch` é NULL se não havia nada a descontar; `missing` diz o que o stock não tinha. */
@Serializable
data class CookResultDto(val batch: BatchDto?, val missing: List<MissingDto>)

/** Para um produto: quanto a receita pedia e quanto faltava no stock, na unidade base. */
@Serializable
data class MissingDto(val productId: String, val needed: String, val missing: String)

/** `pendingItemIds`: os itens em texto livre, que ficam na lista até serem associados a um produto. */
@Serializable
data class ApplyResultDto(val batch: BatchDto, val pendingItemIds: List<String>)
