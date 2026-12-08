package io.github.leand12.grocy.client.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.Catalog
import io.github.leand12.grocy.client.data.CodeLookup
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.NewProduct
import io.github.leand12.grocy.client.data.OffLookup
import io.github.leand12.grocy.client.stock.Choice
import io.github.leand12.grocy.off.OffSuggestionDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Um código que a casa não conhece, à espera de ser juntado a um produto. */
data class UnknownCode(val code: String)

enum class IdentifyStep { Pick, Create }

data class IdentifyUi(
    val code: String,
    val loading: Boolean = true,
    val suggestion: OffSuggestionDto? = null,
    /** Porque não há sugestão: não conhece o código, está desligado ou não respondeu. */
    val problem: OffLookup? = null,
    val query: String = "",
    val matches: List<Choice> = emptyList(),
    val step: IdentifyStep = IdentifyStep.Pick,
    val name: String = "",
    val dimension: String = "count",
    val locations: List<Choice> = emptyList(),
    val locationId: String? = null,
    val dueDays: String = "",
    val dueInvalid: Boolean = false,
    val importImage: Boolean = true,
    val busy: Boolean = false,
)

sealed interface IdentifyEvent {
    data class Identified(val known: CodeLookup.Known) : IdentifyEvent
    data object Failed : IdentifyEvent
}

/**
 * Um código desconhecido (docs/fluxos.md, percurso 3): mostra a sugestão do Open Food Facts e pergunta
 * "Que produto é?". Escolhe-se um produto genérico, ou cria-se um novo só com o nome, a dimensão, a
 * localização e os dias de validade.
 */
class IdentifyViewModel(unknown: UnknownCode, private val store: HouseStore, private val catalog: Catalog) : ViewModel() {
    private val ui = MutableStateFlow(IdentifyUi(unknown.code))
    val state: StateFlow<IdentifyUi> = ui.asStateFlow()
    private val eventChannel = Channel<IdentifyEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    init {
        val locations = store.house.value?.locations?.values.orEmpty().sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
        ui.update { it.copy(locations = locations.map { l -> Choice(l.id, l.name) }, locationId = locations.firstOrNull()?.id) }
        viewModelScope.launch {
            val lookup = try {
                catalog.suggestion(unknown.code)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                OffLookup.Unavailable
            }
            val suggestion = (lookup as? OffLookup.Found)?.suggestion
            ui.update { it.copy(loading = false, suggestion = suggestion, problem = lookup.takeIf { suggestion == null }) }
            setQuery(suggestion?.name.orEmpty())
        }
    }

    fun setQuery(text: String) {
        ui.update { it.copy(query = text, matches = matches(text)) }
    }

    /** Junta o código a um produto que já existe. */
    fun pick(productId: String) = save { catalog.addTo(productId, it.code, it.suggestion, it.importImage) }

    /** Passa ao produto novo, com o nome escrito na pesquisa e a dimensão da embalagem sugerida. */
    fun startCreate() = ui.update {
        it.copy(step = IdentifyStep.Create, name = it.query.trim().ifEmpty { it.suggestion?.name.orEmpty() }, dimension = it.suggestion?.dimension ?: "count")
    }

    fun back() = ui.update { it.copy(step = IdentifyStep.Pick) }

    fun setName(text: String) = ui.update { it.copy(name = text) }

    fun setDimension(dimension: String) = ui.update { it.copy(dimension = dimension) }

    fun setLocation(id: String) = ui.update { it.copy(locationId = id) }

    fun setDueDays(text: String) = ui.update { it.copy(dueDays = text.filter(Char::isDigit), dueInvalid = false) }

    fun toggleImage() = ui.update { it.copy(importImage = !it.importImage) }

    fun create() {
        val current = ui.value
        val days = current.dueDays.takeIf { it.isNotBlank() }?.let { it.toIntOrNull()?.takeIf { d -> d > 0 } ?: return ui.update { u -> u.copy(dueInvalid = true) } }
        if (current.name.isBlank()) return
        save { catalog.create(NewProduct(it.name, it.dimension, it.locationId, days), it.code, it.suggestion, it.importImage) }
    }

    private fun save(block: suspend (IdentifyUi) -> CodeLookup.Known) {
        val current = ui.value
        if (current.busy) return
        ui.update { it.copy(busy = true) }
        viewModelScope.launch {
            val event = try {
                IdentifyEvent.Identified(block(current))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiFailure) {
                // Outra pessoa juntou o mesmo código entretanto: fica o produto dela.
                if (e.code == "barcode_taken") {
                    (catalog.lookup(current.code, online = true) as? CodeLookup.Known)?.let { IdentifyEvent.Identified(it) } ?: IdentifyEvent.Failed
                } else {
                    IdentifyEvent.Failed
                }
            } catch (_: Exception) {
                IdentifyEvent.Failed
            }
            ui.update { it.copy(busy = false) }
            eventChannel.send(event)
        }
    }

    /** Os produtos com alguma palavra do texto (de 3 letras ou mais), primeiro os que têm mais. */
    private fun matches(text: String): List<Choice> {
        val words = text.lowercase().split(' ', ',', '-').filter { it.length > 2 }
        if (words.isEmpty()) return emptyList()
        return store.house.value?.products?.values.orEmpty()
            .filter { !it.archived }
            .mapNotNull { product -> words.count { it in product.name.lowercase() }.takeIf { it > 0 }?.let { product to it } }
            .sortedWith(compareByDescending<Pair<ProductDto, Int>> { it.second }.thenBy { it.first.name.lowercase() })
            .take(5)
            .map { (product, _) -> Choice(product.id, product.name) }
    }
}
