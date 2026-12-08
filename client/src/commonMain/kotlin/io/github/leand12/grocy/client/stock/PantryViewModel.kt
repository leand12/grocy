package io.github.leand12.grocy.client.stock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.byPresence
import io.github.leand12.grocy.client.data.isOpen
import io.github.leand12.grocy.client.data.lotsInUse
import io.github.leand12.grocy.client.data.total
import io.github.leand12.grocy.client.ui.DueTone
import io.github.leand12.grocy.client.ui.dueTone
import io.github.leand12.grocy.client.ui.today
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Um produto na Despensa. [amount] null quer dizer "Há" (por presença) ou "Acabou" (sem stock), conforme
 * [inStock]; [nextDue] é a validade mais próxima.
 */
data class PantryRow(
    val productId: String,
    val name: String,
    val inStock: Boolean,
    val amount: Amount?,
    val opened: Boolean,
    val locations: List<String>,
    val nextDue: String?,
    val tone: DueTone?,
)

data class PantryUi(
    val loaded: Boolean = false,
    /** A casa ainda não tem produtos. */
    val empty: Boolean = false,
    val query: String = "",
    val locations: List<Choice> = emptyList(),
    val location: String? = null,
    val alsoEmpty: Boolean = false,
    val rows: List<PantryRow> = emptyList(),
)

/** A Despensa (docs/fluxos.md, percurso 4): os produtos com stock, com pesquisa e filtro por localização. Funciona sem rede. */
class PantryViewModel(store: HouseStore) : ViewModel() {
    private val query = MutableStateFlow("")
    private val location = MutableStateFlow<String?>(null)
    private val alsoEmpty = MutableStateFlow(false)

    val state: StateFlow<PantryUi> = combine(store.house, query, location, alsoEmpty) { house, query, location, alsoEmpty ->
        if (house == null) PantryUi() else build(house, query, location, alsoEmpty)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PantryUi())

    fun setQuery(text: String) {
        query.value = text
    }

    /** null mostra todas as localizações. */
    fun setLocation(id: String?) {
        location.value = id
    }

    fun toggleAlsoEmpty() {
        alsoEmpty.value = !alsoEmpty.value
    }

    private fun build(house: House, query: String, location: String?, alsoEmpty: Boolean): PantryUi {
        val today = today()
        val text = query.trim().lowercase()
        val rows = house.products.values
            .filter { !it.archived && text in it.name.lowercase() }
            .mapNotNull { product ->
                val all = house.lotsInUse(product.id)
                val lots = if (location == null) all else all.filter { it.locationId == location }
                // Sem stock só aparecem com "Também sem stock", e nunca filtrados por localização.
                if (lots.isEmpty() && (!alsoEmpty || location != null)) return@mapNotNull null
                val next = all.mapNotNull { it.dueDate }.minOrNull()
                PantryRow(
                    productId = product.id,
                    name = product.name,
                    inStock = all.isNotEmpty(),
                    amount = if (product.byPresence || all.isEmpty()) null else house.amount(product, house.total(product.id)),
                    opened = all.any { it.isOpen },
                    locations = all.mapNotNull { lot -> lot.locationId?.let { house.locations[it] } }.distinct()
                        .sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })).map { it.name },
                    nextDue = next,
                    tone = dueTone(next, today, house.settings.dueSoonDays),
                )
            }
            .sortedBy { it.name.lowercase() }
        return PantryUi(
            loaded = true,
            empty = house.products.values.none { !it.archived },
            query = query,
            locations = house.locations.values.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })).map { Choice(it.id, it.name) },
            location = location,
            alsoEmpty = alsoEmpty,
            rows = rows,
        )
    }
}
