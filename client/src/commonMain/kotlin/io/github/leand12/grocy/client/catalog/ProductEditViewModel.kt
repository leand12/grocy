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
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.catalog.ProductUnitInput
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.CategoryLine
import io.github.leand12.grocy.client.data.CatalogEditor
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.categoryTree
import io.github.leand12.grocy.client.data.converter
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.catalog_deleted
import io.github.leand12.grocy.client.resources.catalog_saved
import io.github.leand12.grocy.client.resources.category_created
import io.github.leand12.grocy.client.resources.days_count_invalid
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

/**
 * O formulário de um produto; sem [id], de um produto novo. [created] diz que acabou de ser criado: o
 * ecrã desce até aos códigos e às conversões (docs/fluxos.md, Regras comuns).
 */
@Serializable
data class ProductEditRoute(val id: String? = null, val created: Boolean = false)

/**
 * Os campos do produto como se escrevem: os números em texto, e o mínimo na unidade de visualização. Os
 * valores herdados (docs/catalogo.md, Valores herdados) têm três estados: herdar, sem valor, ou um valor.
 */
data class ProductForm(
    val name: String = "",
    val description: String = "",
    val categoryId: String? = null,
    /** O pai, numa variedade: a categoria, a dimensão e a maneira de contar são as dele. */
    val parentId: String? = null,
    val dimension: String = "count",
    val stockMode: String = "quantity",
    val displayUnitId: String? = null,
    val minStock: String = "",
    val keepInStock: Boolean = false,
    val dueKind: Own<String> = Own.Inherit,
    val purchaseDays: Own<String> = Own.Inherit,
    val openDays: Own<String> = Own.Inherit,
    val purchaseLocation: Own<String> = Own.Inherit,
    val openLocation: Own<String> = Own.Inherit,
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
    /** As categorias em árvore, com o caminho. */
    val categories: List<CategoryLine> = emptyList(),
    /** Os produtos que podem ser o pai: os que não têm pai. */
    val parents: List<ProductDto> = emptyList(),
    val parentName: String? = null,
    /** Um pai não pode ser variedade de outro. */
    val hasVarieties: Boolean = false,
    /** A categoria que uma variedade usa: a do pai. */
    val parentCategory: String? = null,
    val locations: List<NamedItemDto> = emptyList(),
    /** O que cada campo herdaria, e de onde, com o pai e a categoria do formulário. */
    val dueKindHint: Hint<String> = Hint(CatalogTree.DEFAULT_DUE_KIND, null),
    val purchaseDaysHint: Hint<Int?> = Hint(null, null),
    val openDaysHint: Hint<Int?> = Hint(null, null),
    val purchaseLocationHint: Hint<String?> = Hint(null, null),
    val openLocationHint: Hint<String?> = Hint(null, null),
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
    /** Há alterações por guardar. */
    val dirty: Boolean = false,
)

sealed interface ProductEditEvent {
    /** [name] entra no texto, se ele o pedir. */
    data class Message(val message: StringResource, val name: String? = null) : ProductEditEvent
    data class Saved(val name: String) : ProductEditEvent
    data class Created(val id: String, val name: String) : ProductEditEvent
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

    /** O que está gravado: o formulário tem alterações quando é diferente. */
    private val saved = MutableStateFlow(form.value)
    private val busy = MutableStateFlow(false)
    private val eventChannel = Channel<ProductEditEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    val state: StateFlow<ProductEditUi> = combine(store.house, form, saved, connectivity.online, busy) { house, form, saved, online, busy ->
        if (house == null) ProductEditUi() else build(house, form, online, busy).copy(dirty = form != saved)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProductEditUi())

    fun update(change: (ProductForm) -> ProductForm) = form.update(change)

    /** Num produto novo, mudar a dimensão passa a unidade de visualização para a base da dimensão nova. */
    fun setDimension(dimension: String) = form.update { current ->
        val base = store.house.value?.units?.values?.firstOrNull { it.isBase && it.dimension == dimension }
        current.copy(dimension = dimension, displayUnitId = base?.id, minStock = "")
    }

    /**
     * A categoria. Num produto novo, preenche a dimensão, a unidade e a maneira de contar com as sugestões
     * da categoria mais próxima que as tiver (docs/catalogo.md, Categorias); depois podem mudar-se.
     */
    fun setCategory(categoryId: String?) {
        val house = store.house.value ?: return
        form.update { current ->
            val chosen = current.copy(categoryId = categoryId)
            if (route.id != null || categoryId == null) return@update chosen
            val chain = house.tree.categoryChain(categoryId).mapNotNull { house.categories[it] }
            val dimension = chain.firstOrNull { it.dimension != null }
            val stockMode = chain.firstOrNull { it.stockMode != null }?.stockMode ?: chosen.stockMode
            if (dimension == null) return@update chosen.copy(stockMode = stockMode)
            val unit = dimension.displayUnitId ?: house.units.values.firstOrNull { it.isBase && it.dimension == dimension.dimension }?.id
            chosen.copy(dimension = dimension.dimension!!, displayUnitId = unit, stockMode = stockMode, minStock = "")
        }
    }

    /**
     * O pai (docs/catalogo.md, Variedades). Uma variedade fica sem categoria e com a dimensão e a maneira de
     * contar do pai; sair do pai propõe a categoria dele.
     */
    fun setParent(parentId: String?) {
        val house = store.house.value ?: return
        form.update { current ->
            val parent = parentId?.let { house.products[it] }
            if (parent == null) {
                current.copy(parentId = null, categoryId = current.categoryId ?: current.parentId?.let { house.products[it]?.categoryId })
            } else {
                val unit = current.displayUnitId.takeIf { current.dimension == parent.dimension } ?: parent.displayUnitId
                current.copy(parentId = parent.id, categoryId = null, dimension = parent.dimension, stockMode = parent.stockMode, displayUnitId = unit)
            }
        }
    }

    fun save() {
        val house = store.house.value ?: return
        val current = form.value
        val display = current.displayUnitId ?: return
        val converter = house.converter(current.dimension, route.id, current.parentId)
        val minStock = current.minStock.takeIf { current.stockMode == "quantity" && it.isNotBlank() }?.let { text ->
            parse(text)?.let { converter.toBase(it, display) } ?: return message(Res.string.err_invalid_quantity)
        }
        val dueRules = dueRules(current.purchaseDays, current.openDays) ?: return message(Res.string.days_count_invalid)
        val input = ProductInput(
            name = current.name.trim(),
            description = current.description.trim().ifEmpty { null },
            categoryId = current.categoryId.takeIf { current.parentId == null },
            parentId = current.parentId,
            dimension = current.dimension,
            stockMode = current.stockMode,
            displayUnitId = display,
            minStock = minStock?.toString(),
            keepInStock = current.stockMode == "presence" && current.keepInStock,
            dueKind = (current.dueKind as? Own.Value)?.value,
            dueRules = dueRules,
            locationRules = locationRules(current.purchaseLocation, current.openLocation),
            favoriteBarcodeId = current.favoriteBarcodeId,
        )
        val id = route.id
        act {
            val event = if (id == null) {
                ProductEditEvent.Created(editor.createProduct(input), input.name)
            } else {
                editor.updateProduct(id, input)
                ProductEditEvent.Saved(input.name)
            }
            saved.value = current
            event
        }
    }

    /** O que o formulário de uma categoria nova tira da casa. */
    fun categoryOptions(): CategoryOptions? = store.house.value?.let(::CategoryOptions)

    /** Cria a categoria onde se escolhe (docs/fluxos.md, Criar onde se escolhe), e escolhe-a. */
    fun createCategory(category: CategoryForm) {
        val input = categoryOptions()?.input(category) ?: return message(Res.string.days_count_invalid)
        act {
            setCategory(editor.saveCategory(null, input))
            ProductEditEvent.Message(Res.string.category_created, input.name)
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
        // Editar substitui todos os campos: o congelado, que este formulário ainda não mostra, fica como estava.
        val frozen = barcodeId?.let { house.barcodes[it]?.frozen } ?: false
        val input = BarcodeInput(code.trim(), brand.trim().ifEmpty { null }, label.trim().ifEmpty { null }, packQty?.toString(), frozen)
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
        val due = house.dueRules.values.filter { it.productId == product.id }.associateBy { it.event }
        val location = house.locationRules.values.filter { it.productId == product.id }.associateBy { it.event }
        return ProductForm(
            name = product.name,
            description = product.description.orEmpty(),
            categoryId = product.categoryId,
            parentId = product.parentId,
            dimension = product.dimension,
            stockMode = product.stockMode,
            displayUnitId = product.displayUnitId,
            minStock = minStock?.toString()?.replace('.', ',').orEmpty(),
            keepInStock = product.keepInStock,
            dueKind = product.dueKind?.let { Own.Value(it) } ?: Own.Inherit,
            purchaseDays = own(LotEvent.PURCHASE in due, due[LotEvent.PURCHASE]?.days?.toString()),
            openDays = own(LotEvent.OPEN in due, due[LotEvent.OPEN]?.days?.toString()),
            purchaseLocation = own(LotEvent.PURCHASE in location, location[LotEvent.PURCHASE]?.locationId),
            openLocation = own(LotEvent.OPEN in location, location[LotEvent.OPEN]?.locationId),
            favoriteBarcodeId = product.favoriteBarcodeId,
        )
    }

    private fun build(house: House, form: ProductForm, online: Boolean, busy: Boolean): ProductEditUi {
        val product = route.id?.let { house.products[it] }
        val converter = house.converter(form.dimension, route.id, form.parentId)
        val units = house.units.values.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
        val tree = house.tree
        val parent = form.parentId?.let { house.products[it] }
        fun locationHint(event: String) = house.hint(tree.inheritedLocation(form.parentId, form.categoryId, event)).let { hint ->
            Hint(hint.value?.let { house.locations[it]?.name }, hint.from)
        }
        return ProductEditUi(
            loaded = true,
            isNew = product == null,
            form = form,
            archived = product?.archived ?: false,
            imageId = product?.imageId,
            categories = house.categoryTree(),
            parents = house.products.values.filter { it.parentId == null && !it.archived && it.id != route.id }.sortedBy { it.name.lowercase() },
            parentName = parent?.name,
            hasVarieties = product != null && tree.varietiesOf(product.id).isNotEmpty(),
            parentCategory = parent?.categoryId?.let { house.categoryTree().firstOrNull { line -> line.id == it }?.path },
            locations = house.locations.values.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })),
            dueKindHint = house.hint(tree.inheritedDueKind(form.parentId, form.categoryId)),
            purchaseDaysHint = house.hint(tree.inheritedDueDays(form.parentId, form.categoryId, LotEvent.PURCHASE)),
            openDaysHint = house.hint(tree.inheritedDueDays(form.parentId, form.categoryId, LotEvent.OPEN)),
            purchaseLocationHint = locationHint(LotEvent.PURCHASE),
            openLocationHint = locationHint(LotEvent.OPEN),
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

/**
 * As regras de validade próprias, a partir dos campos: herdar não escreve nada, e "sem validade" escreve
 * uma regra sem dias. Devolve null se um número de dias não for válido.
 */
internal fun dueRules(purchase: Own<String>, open: Own<String>): List<DueRuleInput>? =
    listOf(LotEvent.PURCHASE to purchase, LotEvent.OPEN to open).mapNotNull { (event, own) ->
        when (own) {
            Own.Inherit -> null
            Own.None -> DueRuleInput(event, null)
            is Own.Value -> DueRuleInput(event, own.value.trim().toIntOrNull()?.takeIf { it >= 0 } ?: return null)
        }
    }

/** As regras de localização próprias: "Nenhuma" ou "Fica onde está" escrevem uma regra sem localização. */
internal fun locationRules(purchase: Own<String>, open: Own<String>): List<LocationRuleInput> =
    listOf(LotEvent.PURCHASE to purchase, LotEvent.OPEN to open).mapNotNull { (event, own) ->
        when (own) {
            Own.Inherit -> null
            Own.None -> LocationRuleInput(event, null)
            is Own.Value -> LocationRuleInput(event, own.value)
        }
    }
