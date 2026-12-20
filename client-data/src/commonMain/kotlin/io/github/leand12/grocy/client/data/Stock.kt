package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.stock.AdjustInput
import io.github.leand12.grocy.stock.BatchDto
import io.github.leand12.grocy.stock.ConsumeInput
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.LotInput
import io.github.leand12.grocy.stock.OpenInput
import io.github.leand12.grocy.stock.PurchaseInput
import io.github.leand12.grocy.stock.TransferInput
import io.github.leand12.grocy.units.Quantity
import kotlinx.coroutines.CancellationException

/**
 * As operações de stock (docs/stock.md): vão à API, por isso precisam de rede, e um pull traz os lotes
 * como ficaram. Cada uma devolve o batch, para o "Desfazer".
 */
class Stock(private val account: Account, private val sync: Sync) {

    suspend fun purchase(input: PurchaseInput): BatchDto = operate { it.purchase(input) }

    suspend fun consume(input: ConsumeInput): BatchDto = operate { it.consume(input) }

    suspend fun open(input: OpenInput): BatchDto = operate { it.open(input) }

    suspend fun transfer(input: TransferInput): BatchDto = operate { it.transfer(input) }

    suspend fun adjust(input: AdjustInput): BatchDto = operate { it.adjust(input) }

    /** Os lotes voltam ao que eram, e os itens de uma lista aplicada voltam à lista (docs/stock.md, Desfazer). */
    suspend fun undo(batchId: String): BatchDto = operate { it.undo(batchId) }

    /**
     * Corrige um lote (docs/stock.md, Editar um lote): a validade, a data de compra, a loja, o código e a
     * nota. Não é uma operação de stock, por isso não tem "Desfazer" nem fica no histórico.
     */
    suspend fun editLot(lotId: String, input: LotInput): LotDto = operate { it.updateLot(lotId, input) }

    /** O histórico, do mais recente para o mais antigo. */
    suspend fun history(limit: Int = 50): List<BatchDto> = account.api().batches(limit)

    /** O nome das receitas, que não ficam no telemóvel, para o histórico dizer o que se cozinhou. */
    suspend fun recipeNames(): Map<String, String> = account.api().recipes(includeArchived = true).associate { it.id to it.name }

    private suspend fun <T> operate(block: suspend (Api) -> T): T {
        val result = block(account.api())
        // A operação já está feita: se o pull falhar, o próximo traz os lotes.
        try {
            sync.pull()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        return result
    }
}

/** O que um batch fez, pela operação que o criou (docs/stock.md, Operações). */
enum class BatchKind { Cook, Purchase, Consume, Spoil, Open, Freeze, Thaw, Transfer, Adjust }

/**
 * Um batch resumido para o histórico e para o aviso com "Desfazer". [productId] e [amount] só vêm
 * quando o batch mexeu num só produto; [amount] é quanto mudou, na unidade base (num acerto, com
 * sinal), e null num produto por presença. [lotIds] são os lotes que contam para [amount]: os que
 * entraram numa compra ou num acerto, e de onde se tirou nas outras operações.
 */
data class BatchSummary(
    val kind: BatchKind,
    val productIds: List<String>,
    val amount: Quantity?,
    /** Para onde, numa transferência. */
    val locationId: String?,
    val recipeId: String?,
    val lotIds: List<String> = emptyList(),
    /** Ao abrir, o que se gastou logo do que se abriu (a cebola cortada, de que se usou um terço), na unidade base. */
    val used: Quantity? = null,
) {
    val productId: String? get() = productIds.singleOrNull()
}

/**
 * O resumo do batch. [storageOf] diz o tipo de armazenamento de cada localização (`House.storageOf`): mudar
 * para um congelador é congelar, e tirar de lá é descongelar (docs/modelo-de-dados.md, Armazenamento).
 */
fun BatchDto.summary(storageOf: (String?) -> String = { Storage.AMBIENT }): BatchSummary {
    val kinds = movements.map { it.kind }.toSet()
    // Abrir e gastar logo do aberto (OpenInput.usedQty): só se gastou dos lotes que o próprio batch abriu.
    val openedHere = movements.filter { it.kind == "open" && it.qtyBefore == "0" }.map { it.lotId }.toSet()
    val usedFromOpened = movements.filter { it.kind == "consume" }.let { used -> used.isNotEmpty() && used.all { it.lotId in openedHere } }
    val operation = when {
        recipeId != null -> BatchKind.Cook
        "purchase" in kinds -> BatchKind.Purchase
        "spoil" in kinds -> BatchKind.Spoil
        usedFromOpened -> BatchKind.Open
        // Gastar, mudar de sítio ou acertar parte de uma embalagem fechada também a abre, no mesmo batch
        // (docs/stock.md, Lotes abertos): abrir só é a operação quando não há outra.
        "consume" in kinds -> BatchKind.Consume
        "transfer" in kinds -> BatchKind.Transfer
        "adjust" in kinds -> BatchKind.Adjust
        "open" in kinds -> BatchKind.Open
        else -> BatchKind.Adjust
    }
    val main = movements.filter { it.kind == operation.movement }
    val products = movements.map { it.productId }.distinct()
    // Num produto por presença, "há" não tem quantidade.
    val changes = main.map { m -> m.qtyBefore?.let(Quantity::parse) to m.qtyAfter?.let(Quantity::parse) }
    val amount = when {
        products.size != 1 || changes.any { (before, after) -> before == null || after == null } -> null
        operation == BatchKind.Purchase -> changes.fold(Quantity.ZERO) { sum, (before, after) -> sum + after!! - before!! }
        operation == BatchKind.Adjust -> changes.fold(Quantity.ZERO) { sum, (before, after) -> sum + after!! - before!! }
        // Abrir e transferir criam lotes novos: conta só o que saiu dos antigos.
        else -> changes.fold(Quantity.ZERO) { sum, (before, after) -> sum + maxOf(before!! - after!!, Quantity.ZERO) }
    }
    val created = main.filter { it.qtyBefore == "0" }.map { it.lotId }.toSet()
    val destination = if (operation == BatchKind.Transfer) lots.firstOrNull { it.id in created }?.locationId else null
    val counted = if (operation == BatchKind.Purchase || operation == BatchKind.Adjust) main else main.filter { it.lotId !in created }
    // Mudar de sítio entre um congelador e outro tipo é congelar ou descongelar; os lotes de onde se tirou ficam onde estavam.
    val sources = counted.mapNotNull { m -> lots.firstOrNull { it.id == m.lotId } }.map { storageOf(it.locationId) == Storage.FREEZER }
    val intoFreezer = storageOf(destination) == Storage.FREEZER
    val kind = when {
        operation != BatchKind.Transfer || sources.isEmpty() || sources.any { it == intoFreezer } -> operation
        intoFreezer -> BatchKind.Freeze
        else -> BatchKind.Thaw
    }
    val used = if (usedFromOpened && operation == BatchKind.Open) {
        movements.filter { it.kind == "consume" }.fold(Quantity.ZERO) { sum, m -> sum + Quantity.parse(m.qtyBefore!!) - Quantity.parse(m.qtyAfter!!) }
    } else {
        null
    }
    return BatchSummary(kind, products, amount, destination, recipeId, counted.map { it.lotId }.distinct(), used)
}

private val BatchKind.movement: String
    get() = when (this) {
        BatchKind.Cook -> "consume"
        BatchKind.Purchase -> "purchase"
        BatchKind.Consume -> "consume"
        BatchKind.Spoil -> "spoil"
        BatchKind.Open -> "open"
        BatchKind.Freeze, BatchKind.Thaw -> "transfer"
        BatchKind.Transfer -> "transfer"
        BatchKind.Adjust -> "adjust"
    }
