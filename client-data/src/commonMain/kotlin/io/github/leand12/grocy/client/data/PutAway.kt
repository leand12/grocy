package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.stock.ApplyInput
import io.github.leand12.grocy.stock.BatchDto
import io.github.leand12.grocy.stock.ItemVersion
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.LotInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** O resultado de "Arrumar": o batch criado, que também leva os itens em texto livre. */
sealed interface PutAwayResult {
    data class Applied(val batch: BatchDto) : PutAwayResult

    /**
     * Os itens riscados mudaram enquanto se sincronizava, ou há texto livre riscado que o aviso não mostrou:
     * a pessoa confirma o que está riscado e arruma outra vez.
     */
    data object ListChanged : PutAwayResult
}

/**
 * Chegar a casa e arrumar (docs/fluxos.md, percurso 2): aplica ao stock os itens riscados de todas
 * as listas, desfaz, e corrige a validade dos lotes que entraram. Precisa de rede.
 */
class PutAway(private val account: Account, private val store: HouseStore, private val sync: Sync) {
    private val batchesState = MutableStateFlow<List<BatchDto>>(emptyList())

    /** Os batches deste "O que entrou", do mais antigo para o mais recente; os desfeitos saem. */
    val batches: StateFlow<List<BatchDto>> = batchesState.asStateFlow()

    /** Começa um "O que entrou" novo; o anterior esquece-se. */
    fun start() = batchesState.update { emptyList() }

    /**
     * [accepted]: os itens em texto livre que o aviso mostrou. Saem da lista sem entrar no stock, por isso
     * um que a pessoa não viu (outra pessoa riscou-o entretanto) não se arruma sem perguntar outra vez.
     */
    suspend fun apply(accepted: Set<String>): PutAwayResult {
        // Primeiro a outbox e um pull: o servidor tem de ver os mesmos itens, nas mesmas versões.
        var ticked = ticked(sync.sync())
        if (ticked.isEmpty() || ticked.any { !it.hasProduct && it.id !in accepted }) return PutAwayResult.ListChanged
        repeat(2) { attempt ->
            try {
                val batch = account.api().apply(ApplyInput(ticked.map { ItemVersion(it.id, it.version) }))
                batchesState.update { it + batch }
                sync.pull()
                return PutAwayResult.Applied(batch)
            } catch (e: ApiFailure) {
                if (e.code != "list_changed" || attempt > 0) throw e
                val again = ticked(sync.sync())
                // Outra pessoa riscou ou desriscou: em vez de arrumar o que ela mudou, pergunta-se.
                if (again.map { it.id }.toSet() != ticked.map { it.id }.toSet()) return PutAwayResult.ListChanged
                ticked = again
            }
        }
        return PutAwayResult.ListChanged
    }

    /** Desfaz um batch: os lotes voltam ao que eram e os itens voltam à lista, riscados (docs/stock.md, Desfazer). */
    suspend fun undo(batchId: String) {
        account.api().undo(batchId)
        batchesState.update { batches -> batches.filterNot { it.id == batchId } }
        sync.pull()
    }

    /** Corrige a validade de um lote; o resto do lote, o preço incluído, fica como está. A correção não fica no histórico. */
    suspend fun setDueDate(lot: LotDto, label: LabelDate) {
        val input = LotInput(
            label.date, lot.purchasedOn, lot.storeId, lot.barcodeId, lot.note,
            price = lot.price, pricePerQty = lot.pricePerQty,
            dateMode = label.mode, labelKind = label.kind, labelPrecision = label.precision,
        )
        account.api().updateLot(lot.id, input)
        sync.pull()
    }

    private class Ticked(val id: String, val version: Long, val hasProduct: Boolean)

    private fun ticked(house: House) = house.shoppingListItems.values
        .filter { it.inCart && it.appliedBatchId == null }
        .map { Ticked(it.id, it.version, it.productId != null) }
}
