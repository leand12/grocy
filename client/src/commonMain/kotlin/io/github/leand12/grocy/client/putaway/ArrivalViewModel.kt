package io.github.leand12.grocy.client.putaway

import androidx.lifecycle.ViewModel
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.client.data.LabelDate
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.PutAway
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.ui.familyName
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.units.Quantity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Um lote que entrou. [needsDate] destaca apenas um rótulo que ainda faça falta. */
data class ArrivalLot(val lot: LotDto, val name: String, val family: String?, val amount: Amount?, val needsDate: Boolean, val storage: String = Storage.AMBIENT)

data class ArrivalUi(
    val lots: List<ArrivalLot> = emptyList(),
    val busy: Boolean = false,
)

/** Uma coisa a mostrar uma vez: [Applied] traz o batch acabado de criar, para o "Desfazer". */
sealed interface ArrivalEvent {
    data class Applied(val batchId: String, val count: Int) : ArrivalEvent
    data object Undone : ArrivalEvent
    data object UndoConflict : ArrivalEvent
    data object Failed : ArrivalEvent
    /** Já não há nada neste "O que entrou": volta-se à lista. */
    data object Empty : ArrivalEvent
}

/** "O que entrou" (docs/fluxos.md, percurso 2): os lotes do último "Arrumar". */
class ArrivalViewModel(private val putAway: PutAway, store: HouseStore) : ViewModel() {
    private val busy = MutableStateFlow(false)
    private val eventChannel = Channel<ArrivalEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    val state: StateFlow<ArrivalUi> = combine(putAway.batches, store.house, busy) { batches, house, busy ->
        if (house == null) return@combine ArrivalUi(busy = busy)
        val lots = batches.flatMap { batch -> batch.lots }.map { pulled ->
            // A versão da casa, que já tem a validade corrigida; a do batch fica se o pull ainda não chegou.
            val lot = house.lots[pulled.id] ?: pulled
            val product = house.products[lot.productId]
            ArrivalLot(
                lot = lot,
                name = product?.name.orEmpty(),
                family = house.familyName(product),
                amount = product?.let { p -> lot.qty?.let { house.amount(p, lot, Quantity.parse(it)) } },
                storage = lot.storage,
                needsDate = lot.preservation.let { p ->
                    !p.dateSkipped && p.labelDate == null && (Profiles.get(p.profileKey)?.askForLabel
                        ?: (lot.dueDate == null && product?.stockMode == "quantity"))
                },
            )
        }
        ArrivalUi(lots, busy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArrivalUi())

    init {
        // O "Arrumar" da lista acabou de criar este batch: o "Desfazer" aparece logo.
        putAway.batches.value.lastOrNull()?.let { batch ->
            // Contam-se os itens arrumados, e não os lotes: o texto livre também saiu da lista, sem lote.
            val items = store.house.value?.shoppingListItems?.values?.count { it.appliedBatchId == batch.id } ?: batch.lots.size
            viewModelScope.launch { eventChannel.send(ArrivalEvent.Applied(batch.id, items)) }
        }
    }

    fun setDueDate(lot: LotDto, date: LabelDate) = act { putAway.setDueDate(lot, date) }

    fun undo(batchId: String) = act {
        try {
            putAway.undo(batchId)
            eventChannel.send(if (putAway.batches.value.isEmpty()) ArrivalEvent.Empty else ArrivalEvent.Undone)
        } catch (e: ApiFailure) {
            if (e.code == "undo_conflict") eventChannel.send(ArrivalEvent.UndoConflict) else throw e
        }
    }

    private fun act(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                eventChannel.send(ArrivalEvent.Failed)
            } finally {
                busy.value = false
            }
        }
    }
}
