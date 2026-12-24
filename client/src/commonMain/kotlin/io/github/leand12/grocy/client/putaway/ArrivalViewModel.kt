package io.github.leand12.grocy.client.putaway

import androidx.lifecycle.ViewModel
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.client.data.LabelDate
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.Catalog
import io.github.leand12.grocy.client.data.CodeLookup
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.PutAway
import io.github.leand12.grocy.client.data.PutAwayResult
import io.github.leand12.grocy.client.data.ShoppingLists
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.storageOf
import io.github.leand12.grocy.client.ui.familyName
import io.github.leand12.grocy.client.ui.spokenName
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
data class ArrivalLot(val lot: LotDto, val name: String, val family: String?, val amount: Amount?, val location: String?, val needsDate: Boolean, val storage: String = Storage.AMBIENT)

/** Um item riscado à espera de arrumar: em texto livre (por associar) ou já com produto. */
data class WaitingItem(val id: String, val name: String, val family: String?, val hasProduct: Boolean)

data class ArrivalUi(
    val lots: List<ArrivalLot> = emptyList(),
    val waiting: List<WaitingItem> = emptyList(),
    val busy: Boolean = false,
)

/** Uma coisa a mostrar uma vez: [Applied] traz o batch acabado de criar, para o "Desfazer". */
sealed interface ArrivalEvent {
    data class Applied(val batchId: String, val count: Int) : ArrivalEvent
    data object Undone : ArrivalEvent
    data object UndoConflict : ArrivalEvent
    data object Failed : ArrivalEvent
    data object ListChanged : ArrivalEvent
    /** Já não há nada neste "O que entrou": volta-se à lista. */
    data object Empty : ArrivalEvent
}

/** "O que entrou" (docs/fluxos.md, percurso 2): os lotes do último "Arrumar" e o texto livre por associar. */
class ArrivalViewModel(private val putAway: PutAway, store: HouseStore, private val lists: ShoppingLists, private val catalog: Catalog) : ViewModel() {
    private val busy = MutableStateFlow(false)
    private val identifyingState = MutableStateFlow<Pair<String, String>?>(null)

    /** O item a associar e o código lido, que a casa ainda não conhece: "Que produto é?". */
    val identifying: StateFlow<Pair<String, String>?> = identifyingState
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
                location = lot.locationId?.let { house.locations[it]?.name },
                storage = house.storageOf(lot.locationId),
                needsDate = lot.preservation?.let { p ->
                    !p.dateSkipped && p.labelDate == null && (Profiles.get(p.profileKey)?.askForLabel
                        ?: (lot.dueDate == null && product?.stockMode == "quantity"))
                } ?: (lot.dueDate == null && product?.stockMode == "quantity"),
            )
        }
        val waiting = house.shoppingListItems.values
            .filter { it.inCart && it.appliedBatchId == null }
            .map { item ->
                val product = item.productId?.let { house.products[it] }
                WaitingItem(item.id, product?.name ?: item.freeText.orEmpty(), house.familyName(product), product != null)
            }
            .sortedBy { spokenName(it.name, it.family).lowercase() }
        ArrivalUi(lots, waiting, busy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArrivalUi())

    init {
        // O "Arrumar" da lista acabou de criar este batch: o "Desfazer" aparece logo.
        putAway.batches.value.lastOrNull()?.let { batch ->
            viewModelScope.launch { eventChannel.send(ArrivalEvent.Applied(batch.id, batch.lots.size)) }
        }
    }

    fun setDueDate(lot: LotDto, date: LabelDate) = act { putAway.setDueDate(lot, date) }

    fun associate(itemId: String, productId: String) = act { lists.setProduct(itemId, productId) }

    /** Associar lendo a embalagem (docs/fluxos.md, percurso 2): um código conhecido associa logo. */
    fun scannedFor(itemId: String, code: String) = act {
        when (val lookup = catalog.lookup(code, online = true)) {
            is CodeLookup.Known -> lists.setProduct(itemId, lookup.productId)
            is CodeLookup.Unknown -> identifyingState.value = itemId to lookup.code
        }
    }

    fun identifiedFor(itemId: String, known: CodeLookup.Known) {
        identifyingState.value = null
        associate(itemId, known.productId)
    }

    fun dismissIdentify() {
        identifyingState.value = null
    }

    /** Arruma o que ficou: os itens acabados de associar, e outros que entretanto tenham sido riscados. */
    fun applyAgain() = act {
        when (val result = putAway.apply()) {
            is PutAwayResult.Applied -> result.batch?.let { eventChannel.send(ArrivalEvent.Applied(it.id, it.lots.size)) }
            PutAwayResult.ListChanged -> eventChannel.send(ArrivalEvent.ListChanged)
        }
    }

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
