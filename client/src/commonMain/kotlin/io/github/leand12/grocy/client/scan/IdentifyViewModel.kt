package io.github.leand12.grocy.client.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.client.catalog.CategoryForm
import io.github.leand12.grocy.client.catalog.CategoryOptions
import io.github.leand12.grocy.client.catalog.Hint
import io.github.leand12.grocy.client.catalog.hint
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.Catalog
import io.github.leand12.grocy.client.data.CatalogEditor
import io.github.leand12.grocy.client.data.CategoryLine
import io.github.leand12.grocy.client.data.CodeLookup
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.NewProduct
import io.github.leand12.grocy.client.data.OffLookup
import io.github.leand12.grocy.client.data.categoryTree
import io.github.leand12.grocy.client.data.storageOf
import io.github.leand12.grocy.client.stock.Choice
import io.github.leand12.grocy.client.ui.familyName
import io.github.leand12.grocy.off.OffSuggestionDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * O que o painel identifica: um código que a casa não conhece, à espera de ser juntado a um produto, ou,
 * sem [code], só um produto novo com o nome [name], onde se escolhe um e ele não existe (docs/fluxos.md,
 * Criar onde se escolhe).
 */
data class IdentifyRequest(val code: String?, val name: String = "")

enum class IdentifyStep { Pick, Create }

data class IdentifyUi(
    /** Sem código, é só um produto novo. */
    val code: String?,
    val loading: Boolean = true,
    val suggestion: OffSuggestionDto? = null,
    /** Porque não há sugestão: não conhece o código, está desligado ou não respondeu. */
    val problem: OffLookup? = null,
    val query: String = "",
    val matches: List<Choice> = emptyList(),
    val step: IdentifyStep = IdentifyStep.Pick,
    val name: String = "",
    val dimension: String = "count",
    /** A categoria (pelo caminho) ou o pai, que dão o resto por herança. */
    val categories: List<CategoryLine> = emptyList(),
    val categoryId: String? = null,
    val parents: List<ProductDto> = emptyList(),
    val parentId: String? = null,
    val parentName: String? = null,
    val locations: List<Choice> = emptyList(),
    /** NULL herda; uma localização é uma exceção. */
    val locationId: String? = null,
    /** Vazio herda; um número de dias é uma exceção. */
    val dueDays: String = "",
    val locationHint: Hint<String?> = Hint(null, null),
    val dueHint: Hint<Int?> = Hint(null, null),
    val dueInvalid: Boolean = false,
    val importImage: Boolean = true,
    val busy: Boolean = false,
)

sealed interface IdentifyEvent {
    data class Identified(val known: CodeLookup.Known) : IdentifyEvent

    /** Um produto novo, sem código. */
    data class Created(val productId: String, val name: String) : IdentifyEvent
    data object Failed : IdentifyEvent
}

/**
 * Um código desconhecido (docs/fluxos.md, percurso 3): mostra a sugestão do Open Food Facts e pergunta
 * "Que produto é?". Escolhe-se um produto genérico, ou cria-se um novo só com o nome, a dimensão, a
 * localização e os dias de validade. Sem código, começa logo no produto novo.
 */
class IdentifyViewModel(
    request: IdentifyRequest,
    private val store: HouseStore,
    private val catalog: Catalog,
    private val editor: CatalogEditor,
) : ViewModel() {
    private val ui = MutableStateFlow(IdentifyUi(request.code))
    val state: StateFlow<IdentifyUi> = ui.asStateFlow()
    private val eventChannel = Channel<IdentifyEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    init {
        val house = store.house.value
        val locations = house?.locations?.values.orEmpty().sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
        ui.update {
            it.copy(
                locations = locations.map { l -> Choice(l.id, l.name) },
                categories = house?.categoryTree().orEmpty(),
                parents = house?.products?.values.orEmpty().filter { p -> p.parentId == null && !p.archived }.sortedBy { p -> p.name.lowercase() },
            ).withHints()
        }
        val code = request.code
        if (code == null) {
            ui.update { it.copy(loading = false, step = IdentifyStep.Create, name = request.name) }
        } else {
            lookUp(code)
        }
    }

    private fun lookUp(code: String) {
        viewModelScope.launch {
            val lookup = try {
                catalog.suggestion(code)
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
    fun pick(productId: String) {
        val code = ui.value.code ?: return
        save { IdentifyEvent.Identified(catalog.addTo(productId, code, it.suggestion, it.importImage)) }
    }

    /** Passa ao produto novo, com o nome escrito na pesquisa e a dimensão da embalagem sugerida. */
    fun startCreate() = ui.update {
        it.copy(step = IdentifyStep.Create, name = it.query.trim().ifEmpty { it.suggestion?.name.orEmpty() }, dimension = it.suggestion?.dimension ?: "count")
    }

    fun back() = ui.update { it.copy(step = IdentifyStep.Pick) }

    fun setName(text: String) = ui.update { it.copy(name = text) }

    fun setDimension(dimension: String) = ui.update { it.copy(dimension = dimension) }

    /** NULL volta a herdar. */
    fun setLocation(id: String?) = ui.update { it.copy(locationId = id).withHints() }

    /**
     * A categoria. Sem embalagem sugerida, a dimensão vem da categoria mais próxima que a sugira
     * (docs/clientes.md, Ler códigos).
     */
    fun setCategory(id: String?) = ui.update { current ->
        val house = store.house.value
        val suggested = id?.let { house?.tree?.categoryChain(it)?.firstNotNullOfOrNull { c -> house.categories[c]?.dimension } }
        val dimension = current.suggestion?.dimension ?: suggested ?: current.dimension
        current.copy(categoryId = id, parentId = null, parentName = null, dimension = dimension).withHints()
    }

    /** O pai: a variedade fica com a dimensão dele, e sem categoria (usa a do pai). */
    fun setParent(id: String?) = ui.update { current ->
        val parent = id?.let { store.house.value?.products?.get(it) }
        current.copy(parentId = parent?.id, parentName = parent?.name, categoryId = null, dimension = parent?.dimension ?: current.dimension).withHints()
    }

    fun setDueDays(text: String) = ui.update { it.copy(dueDays = text.filter(Char::isDigit), dueInvalid = false) }

    fun toggleImage() = ui.update { it.copy(importImage = !it.importImage) }

    fun create() {
        val current = ui.value
        val days = current.dueDays.takeIf { it.isNotBlank() }?.let { it.toIntOrNull()?.takeIf { d -> d > 0 } ?: return ui.update { u -> u.copy(dueInvalid = true) } }
        if (current.name.isBlank()) return
        val stockMode = current.parentId?.let { store.house.value?.products?.get(it)?.stockMode }
            ?: current.categoryId?.let { id -> store.house.value?.let { h -> h.tree.categoryChain(id).firstNotNullOfOrNull { c -> h.categories[c]?.stockMode } } }
            ?: "quantity"
        val product = NewProduct(current.name, current.dimension, current.locationId, days, current.categoryId, current.parentId, stockMode)
        save {
            val code = it.code
            if (code == null) {
                IdentifyEvent.Created(catalog.create(product), product.name.trim())
            } else {
                IdentifyEvent.Identified(catalog.create(product, code, it.suggestion, it.importImage))
            }
        }
    }

    /** O que o formulário de uma categoria nova tira da casa. */
    fun categoryOptions(): CategoryOptions? = store.house.value?.let(::CategoryOptions)

    /** Cria a categoria onde se escolhe (docs/fluxos.md, Criar onde se escolhe), e escolhe-a. */
    fun createCategory(category: CategoryForm) {
        val input = categoryOptions()?.input(category) ?: return
        if (ui.value.busy) return
        ui.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                val id = editor.saveCategory(null, input)
                ui.update { it.copy(categories = store.house.value?.categoryTree().orEmpty()) }
                setCategory(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                eventChannel.send(IdentifyEvent.Failed)
            } finally {
                ui.update { it.copy(busy = false) }
            }
        }
    }

    /** O que o produto novo herdaria com a categoria ou o pai escolhidos, para o formulário mostrar. */
    private fun IdentifyUi.withHints(): IdentifyUi {
        val house = store.house.value ?: return this
        val location = house.hint(house.tree.inheritedLocation(parentId, categoryId, LotEvent.PURCHASE))
        // Os dias são os do tipo de armazenamento do sítio onde se guarda: o escolhido, ou o herdado.
        val storage = house.storageOf(locationId ?: location.value)
        return copy(
            locationHint = Hint(location.value?.let { house.locations[it]?.name }, location.from),
            dueHint = house.hint(house.tree.inheritedDueDays(parentId, categoryId, storage)),
        )
    }

    private fun save(block: suspend (IdentifyUi) -> IdentifyEvent) {
        val current = ui.value
        if (current.busy) return
        ui.update { it.copy(busy = true) }
        viewModelScope.launch {
            val event = try {
                block(current)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiFailure) {
                // Outra pessoa juntou o mesmo código entretanto: fica o produto dela.
                val code = current.code
                if (e.code == "barcode_taken" && code != null) {
                    (catalog.lookup(code, online = true) as? CodeLookup.Known)?.let { IdentifyEvent.Identified(it) } ?: IdentifyEvent.Failed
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
            .map { (product, _) -> Choice(product.id, product.name, store.house.value?.familyName(product)) }
    }
}
