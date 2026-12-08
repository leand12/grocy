package io.github.leand12.grocy.client.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.CatalogTree
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.LocationRuleInput
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.catalog.ProductUnitInput
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.CatalogEditor
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.converter
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.catalog_deleted
import io.github.leand12.grocy.client.resources.catalog_saved
import io.github.leand12.grocy.client.resources.err_invalid_quantity
import io.github.leand12.grocy.client.resources.image_failed
import io.github.leand12.grocy.client.resources.image_removed
import io.github.leand12.grocy.client.resources.image_saved
import io.github.leand12.grocy.client.stock.parse
import io.github.leand12.grocy.units.Quantity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource

/** O formulário de um produto; sem [id], de um produto novo. */
@Serializable
data class ProductEditRoute(val id: String? = null)

/** Os campos do produto como se escrevem: os números em texto, e o mínimo na unidade de visualização. */
data class ProductForm(
    val name: String = "",
    val description: String = "",
    val categoryId: String? = null,
    /** O pai de uma variedade; o formulário ainda não o muda, mas não o pode perder ao gravar. */
    val parentId: String? = null,
    val locationId: String? = null,
    val dimension: String = "count",
    val stockMode: String = "quantity",
    val displayUnitId: String? = null,
    val minStock: String = "",
    val keepInStock: Boolean = false,
    /** NULL herda. */
    val dueKind: String? = null,
    val dueDays: String = "",
    val dueAfterOpen: String = "",
    val favoriteBarcodeId: String? = null,
)

/** Um código do produto, com o conteúdo da embalagem na unidade de visualização. */
data class BarcodeLine(val barcode: BarcodeDto, val pack: Amount?, val packInDisplay: Quantity?)

/** "1 pacote = 500 g": [unitQty] da unidade vale [base] na unidade base do produto. */
data class ConversionLine(val unit: UnitDto, val unitQty: Quantity, val base: Amount?)

data class ProductEditUi(
    val loaded: Boolean = false,
    val isNew: Boolean = true,
    val form: ProductForm = ProductForm(),
    val archived: Boolean = false,
    /** A imagem do próprio produto, e não a mostrada: a das embalagens está em cada código. */
    val imageId: String? = null,
    val categories: List<NamedItemDto> = emptyList(),
    /** O tipo de validade que vale quando o produto não tem o seu. */
    val inheritedDueKind: String = CatalogTree.DEFAULT_DUE_KIND,
    val locations: List<NamedItemDto> = emptyList(),
    /** As unidades em que o produto se pode mostrar: as que convertem para ele. */
    val displayUnits: List<UnitDto> = emptyList(),
    val displayUnit: UnitDto? = null,
    val baseUnit: UnitDto? = null,
    val barcodes: List<BarcodeLine> = emptyList(),
    val conversions: List<ConversionLine> = emptyList(),
    /** As unidades para uma conversão nova: as de outra dimensão e as embalagens. */
    val conversionUnits: List<UnitDto> = emptyList(),
    val online: Boolean = true,
    val busy: Boolean = false,
)

sealed interface ProductEditEvent {
    data class Message(val message: StringResource) : ProductEditEvent
    data class Created(val id: String) : ProductEditEvent
    data object Deleted : ProductEditEvent
}

/** O formulário de um produto (docs/catalogo.md, Produtos), com os códigos de barras e as conversões. */
class ProductEditViewModel(
    private val route: ProductEditRoute,
    private val store: HouseStore,
    private val editor: CatalogEditor,
    connectivity: Connectivity,
) : ViewModel() {
    private val form = MutableStateFlow(initialForm())
    private val busy = MutableStateFlow(false)
    private val eventChannel = Channel<ProductEditEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    val state: StateFlow<ProductEditUi> = combine(store.house, form, connectivity.online, busy) { house, form, online, busy ->
        if (house == null) ProductEditUi() else build(house, form, online, busy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProductEditUi())

    fun update(change: (ProductForm) -> ProductForm) = form.update(change)

    /** Num produto novo, mudar a dimensão passa a unidade de visualização para a base da dimensão nova. */
    fun setDimension(dimension: String) = form.update { current ->
        val base = store.house.value?.units?.values?.firstOrNull { it.isBase && it.dimension == dimension }
        current.copy(dimension = dimension, displayUnitId = base?.id, minStock = "")
    }

    fun save() {
        val house = store.house.value ?: return
        val current = form.value
        val display = current.displayUnitId ?: return
        val converter = house.converter(current.dimension, route.id)
        val minStock = current.minStock.takeIf { current.stockMode == "quantity" && it.isNotBlank() }?.let { text ->
            parse(text)?.let { converter.toBase(it, display) } ?: return message(Res.string.err_invalid_quantity)
        }
        val input = ProductInput(
            name = current.name.trim(),
            description = current.description.trim().ifEmpty { null },
            categoryId = current.categoryId,
            parentId = current.parentId,
            dimension = current.dimension,
            stockMode = current.stockMode,
            displayUnitId = display,
            minStock = minStock?.toString(),
            keepInStock = current.stockMode == "presence" && current.keepInStock,
            dueKind = current.dueKind,
            dueRules = ownRules(house.dueRules.values.filter { it.productId == route.id }.associate { it.event to it.days }, dueForm(current))
                .map { (event, days) -> DueRuleInput(event, days) },
            locationRules = ownRules(
                house.locationRules.values.filter { it.productId == route.id }.associate { it.event to it.locationId },
                mapOf(LotEvent.PURCHASE to current.locationId),
            ).map { (event, locationId) -> LocationRuleInput(event, locationId) },
            favoriteBarcodeId = current.favoriteBarcodeId,
        )
        val id = route.id
        act {
            if (id == null) {
                ProductEditEvent.Created(editor.createProduct(input))
            } else {
                editor.updateProduct(id, input)
                ProductEditEvent.Message(Res.string.catalog_saved)
            }
        }
    }

    fun toggleArchived() {
        val id = route.id ?: return
        val archived = store.house.value?.products?.get(id)?.archived ?: return
        act {
            editor.setArchived(id, !archived)
            ProductEditEvent.Message(Res.string.catalog_saved)
        }
    }

    fun delete() {
        val id = route.id ?: return
        act {
            editor.deleteProduct(id)
            ProductEditEvent.Deleted
        }
    }

    /** O conteúdo da embalagem escreve-se na unidade de visualização; vazio, não se sabe. */
    fun saveBarcode(barcodeId: String?, code: String, brand: String, label: String, pack: String) {
        val id = route.id ?: return
        val house = store.house.value ?: return
        val product = house.products[id] ?: return
        val packQty = pack.takeIf { it.isNotBlank() }?.let { text ->
            parse(text)?.let { house.converter(product).toBase(it, product.displayUnitId) } ?: return message(Res.string.err_invalid_quantity)
        }
        val input = BarcodeInput(code.trim(), brand.trim().ifEmpty { null }, label.trim().ifEmpty { null }, packQty?.toString())
        act {
            editor.saveBarcode(id, barcodeId, input)
            ProductEditEvent.Message(Res.string.catalog_saved)
        }
    }

    fun deleteBarcode(barcodeId: String) {
        val id = route.id ?: return
        act {
            editor.deleteBarcode(id, barcodeId)
            ProductEditEvent.Message(Res.string.catalog_deleted)
        }
    }

    /** "[unitQty] [unitId] = [baseQty] na unidade base do produto". */
    fun saveConversion(unitId: String, unitQty: String, baseQty: String) {
        val id = route.id ?: return
        val units = parse(unitQty)?.takeIf { it > Quantity.ZERO } ?: return message(Res.string.err_invalid_quantity)
        val base = parse(baseQty)?.takeIf { it > Quantity.ZERO } ?: return message(Res.string.err_invalid_quantity)
        act {
            editor.saveConversion(id, unitId, ProductUnitInput(units.toString(), base.toString()))
            ProductEditEvent.Message(Res.string.catalog_saved)
        }
    }

    /** A imagem do produto ou, com [barcodeId], a da embalagem; sem [bytes], remove-se. */
    fun setImage(barcodeId: String?, bytes: ByteArray?) {
        val id = route.id ?: return
        act {
            editor.setImage(id, barcodeId, bytes)
            ProductEditEvent.Message(if (bytes == null) Res.string.image_removed else Res.string.image_saved)
        }
    }

    /** A imagem escolhida não se conseguiu ler. */
    fun imageFailed() = message(Res.string.image_failed)

    fun deleteConversion(unitId: String) {
        val id = route.id ?: return
        act {
            editor.deleteConversion(id, unitId)
            ProductEditEvent.Message(Res.string.catalog_deleted)
        }
    }

    private fun message(message: StringResource) {
        eventChannel.trySend(ProductEditEvent.Message(message))
    }

    private fun act(block: suspend () -> ProductEditEvent) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            val event = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProductEditEvent.Message(catalogError(e))
            } finally {
                busy.value = false
            }
            eventChannel.send(event)
        }
    }

    private fun initialForm(): ProductForm {
        val house = store.house.value ?: return ProductForm()
        val product = route.id?.let { house.products[it] }
        if (product == null) {
            // Um produto novo começa à unidade, como os ovos; muda-se a dimensão no formulário.
            val base = house.units.values.firstOrNull { it.isBase && it.dimension == "count" }
            return ProductForm(displayUnitId = base?.id)
        }
        val minStock = product.minStock?.let { house.converter(product).fromBase(Quantity.parse(it), product.displayUnitId) }
        return ProductForm(
            name = product.name,
            description = product.description.orEmpty(),
            categoryId = product.categoryId,
            parentId = product.parentId,
            locationId = house.locationRules.values.firstOrNull { it.productId == product.id && it.event == LotEvent.PURCHASE }?.locationId,
            dimension = product.dimension,
            stockMode = product.stockMode,
            displayUnitId = product.displayUnitId,
            minStock = minStock?.toString()?.replace('.', ',').orEmpty(),
            keepInStock = product.keepInStock,
            dueKind = product.dueKind,
            dueDays = ownDays(house, product.id, LotEvent.PURCHASE),
            dueAfterOpen = ownDays(house, product.id, LotEvent.OPEN),
            favoriteBarcodeId = product.favoriteBarcodeId,
        )
    }

    private fun build(house: House, form: ProductForm, online: Boolean, busy: Boolean): ProductEditUi {
        val product = route.id?.let { house.products[it] }
        val converter = house.converter(form.dimension, route.id)
        val ordered = { items: Collection<NamedItemDto> -> items.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })) }
        val units = house.units.values.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
        return ProductEditUi(
            loaded = true,
            isNew = product == null,
            form = form,
            archived = product?.archived ?: false,
            imageId = product?.imageId,
            categories = ordered(house.categories.values.map { NamedItemDto(it.id, it.name, it.sortOrder) }),
            inheritedDueKind = product?.let { house.tree.dueKind(it.id).value } ?: CatalogTree.DEFAULT_DUE_KIND,
            locations = ordered(house.locations.values),
            displayUnits = units.filter { converter.isConvertible(it.id) },
            displayUnit = form.displayUnitId?.let { house.units[it] },
            baseUnit = units.firstOrNull { it.isBase && it.dimension == form.dimension },
            barcodes = product?.let { p ->
                house.barcodes.values.filter { it.productId == p.id }.sortedBy { it.id }.map { barcode ->
                    val pack = barcode.packQty?.let(Quantity::parse)
                    BarcodeLine(barcode, pack?.let { house.amount(p, it) }, pack?.let { house.converter(p).fromBase(it, p.displayUnitId) })
                }
            }.orEmpty(),
            conversions = product?.let { p ->
                val base = units.firstOrNull { it.isBase && it.dimension == p.dimension }
                house.productUnits.values.filter { it.productId == p.id }.mapNotNull { conversion ->
                    val unit = house.units[conversion.unitId] ?: return@mapNotNull null
                    ConversionLine(unit, Quantity.parse(conversion.unitQty), base?.let { Amount(Quantity.parse(conversion.baseQty), it) })
                }
            }.orEmpty(),
            conversionUnits = units.filter { it.dimension != form.dimension },
            online = online,
            busy = busy,
        )
    }
}

/** Os dias de validade do formulário, por evento: vazio é NULL. */
private fun dueForm(form: ProductForm): Map<String, Int?> =
    mapOf(LotEvent.PURCHASE to form.dueDays.toIntOrNull(), LotEvent.OPEN to form.dueAfterOpen.toIntOrNull())

/** Os dias de uma regra própria do produto, para o campo; vazio se herda ou se é "sem validade". */
private fun ownDays(house: House, productId: String, event: String): String =
    house.dueRules.values.firstOrNull { it.productId == productId && it.event == event }?.days?.toString().orEmpty()

/**
 * As regras próprias do produto, com os campos do formulário por cima. O formulário só tem a validade na
 * compra e depois de aberto e o sítio na compra; as outras regras ficam como estão. Um campo vazio herda,
 * mas uma regra "sem valor" que o produto já tenha fica, porque o formulário ainda não a distingue.
 */
private fun <T : Any> ownRules(own: Map<String, T?>, form: Map<String, T?>): Map<String, T?> =
    own.filterKeys { it !in form } + form.mapNotNull { (event, value) ->
        when {
            value != null -> event to value
            own.containsKey(event) && own[event] == null -> event to null
            else -> null
        }
    }
