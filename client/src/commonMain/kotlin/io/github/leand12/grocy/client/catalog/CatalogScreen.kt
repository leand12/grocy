package io.github.leand12.grocy.client.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.catalog.UnitInput
import io.github.leand12.grocy.client.data.NamedKind
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.catalog
import io.github.leand12.grocy.client.resources.catalog_archived
import io.github.leand12.grocy.client.resources.catalog_archived_tag
import io.github.leand12.grocy.client.resources.catalog_categories
import io.github.leand12.grocy.client.resources.catalog_locations
import io.github.leand12.grocy.client.resources.catalog_meal_slots
import io.github.leand12.grocy.client.resources.catalog_nothing
import io.github.leand12.grocy.client.resources.catalog_offline
import io.github.leand12.grocy.client.resources.catalog_own_both
import io.github.leand12.grocy.client.resources.catalog_own_due
import io.github.leand12.grocy.client.resources.catalog_own_place
import io.github.leand12.grocy.client.resources.catalog_pack_unit
import io.github.leand12.grocy.client.resources.catalog_presence
import io.github.leand12.grocy.client.resources.catalog_products
import io.github.leand12.grocy.client.resources.catalog_search
import io.github.leand12.grocy.client.resources.catalog_stores
import io.github.leand12.grocy.client.resources.catalog_system_unit
import io.github.leand12.grocy.client.resources.catalog_unit_factor
import io.github.leand12.grocy.client.resources.catalog_units
import io.github.leand12.grocy.client.resources.catalog_varieties
import io.github.leand12.grocy.client.resources.delete
import io.github.leand12.grocy.client.resources.dimension_count
import io.github.leand12.grocy.client.resources.dimension_mass
import io.github.leand12.grocy.client.resources.dimension_volume
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_arrow_downward
import io.github.leand12.grocy.client.resources.ic_arrow_upward
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_expand_less
import io.github.leand12.grocy.client.resources.ic_expand_more
import io.github.leand12.grocy.client.resources.ic_search
import io.github.leand12.grocy.client.resources.list_no_category
import io.github.leand12.grocy.client.resources.location_edit
import io.github.leand12.grocy.client.resources.location_storage
import io.github.leand12.grocy.client.resources.location_storage_help
import io.github.leand12.grocy.client.resources.named_delete_note
import io.github.leand12.grocy.client.resources.named_down
import io.github.leand12.grocy.client.resources.named_edit
import io.github.leand12.grocy.client.resources.named_name
import io.github.leand12.grocy.client.resources.named_new_category
import io.github.leand12.grocy.client.resources.named_new_location
import io.github.leand12.grocy.client.resources.named_new_meal_slot
import io.github.leand12.grocy.client.resources.named_new_store
import io.github.leand12.grocy.client.resources.named_up
import io.github.leand12.grocy.client.resources.pantry_hide_varieties
import io.github.leand12.grocy.client.resources.pantry_show_varieties
import io.github.leand12.grocy.client.resources.product_keep
import io.github.leand12.grocy.client.resources.product_minimum
import io.github.leand12.grocy.client.resources.product_new
import io.github.leand12.grocy.client.resources.save
import io.github.leand12.grocy.client.resources.unit_abbreviation
import io.github.leand12.grocy.client.resources.unit_delete
import io.github.leand12.grocy.client.resources.unit_edit
import io.github.leand12.grocy.client.resources.unit_factor
import io.github.leand12.grocy.client.resources.unit_kind
import io.github.leand12.grocy.client.resources.unit_kind_pack
import io.github.leand12.grocy.client.resources.unit_kind_pack_text
import io.github.leand12.grocy.client.resources.unit_name
import io.github.leand12.grocy.client.resources.unit_new
import io.github.leand12.grocy.client.resources.unit_plural
import io.github.leand12.grocy.client.stock.SheetColumn
import io.github.leand12.grocy.client.ui.ChipChoices
import io.github.leand12.grocy.client.ui.FAB_CLEARANCE
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.ProductThumb
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.SectionHeader
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.displayUnitLabel
import io.github.leand12.grocy.client.ui.placeIcon
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.client.ui.unitLabel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private val SECTIONS = listOf(
    CatalogSection.Products to Res.string.catalog_products,
    CatalogSection.Units to Res.string.catalog_units,
    CatalogSection.Categories to Res.string.catalog_categories,
    CatalogSection.Locations to Res.string.catalog_locations,
    CatalogSection.Stores to Res.string.catalog_stores,
    CatalogSection.MealSlots to Res.string.catalog_meal_slots,
)

private val CatalogSection.kind: NamedKind?
    get() = when (this) {
        CatalogSection.Categories -> NamedKind.Category
        CatalogSection.Locations -> NamedKind.Location
        CatalogSection.Stores -> NamedKind.Store
        CatalogSection.MealSlots -> NamedKind.MealSlot
        else -> null
    }

private val NamedKind.newLabel: StringResource
    get() = when (this) {
        NamedKind.Category -> Res.string.named_new_category
        NamedKind.Location -> Res.string.named_new_location
        NamedKind.Store -> Res.string.named_new_store
        NamedKind.MealSlot -> Res.string.named_new_meal_slot
    }

/**
 * O catálogo (docs/fluxos.md, Navegação): os produtos, as unidades, as categorias (que agrupam a
 * lista), as localizações, as lojas e as refeições do dia. Desenha-se para a web, mas é o mesmo no
 * Android. Tocar num produto abre o formulário.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(onBack: () -> Unit, onProduct: (String?) -> Unit, vm: CatalogViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalMessages.current.host
    var section by rememberSaveable { mutableStateOf(CatalogSection.Products) }
    var editingNamed by remember { mutableStateOf<Pair<NamedKind, NamedItemDto?>?>(null) }
    var editingCategory by remember { mutableStateOf<CategoryForm?>(null) }
    var editingUnit by remember { mutableStateOf<UnitDto?>(null) }
    var creatingUnit by remember { mutableStateOf(false) }
    LaunchedEffect(vm) { vm.events.collect { snackbar.showSnackbar(it.name?.let { name -> getString(it.text, name) } ?: getString(it.text)) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.catalog)) },
                navigationIcon = { IconButton(onBack) { Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.back)) } },
            )
        },
        floatingActionButton = {
            if (state.online) {
                val (label, onClick) = when (section) {
                    CatalogSection.Products -> Res.string.product_new to { onProduct(null) }
                    CatalogSection.Units -> Res.string.unit_new to { creatingUnit = true }
                    CatalogSection.Categories -> Res.string.named_new_category to { editingCategory = CategoryForm() }
                    else -> section.kind!!.let { kind -> kind.newLabel to { editingNamed = kind to null } }
                }
                ExtendedFloatingActionButton(onClick = onClick, icon = { Icon(painterResource(Res.drawable.ic_add), null) }, text = { Text(stringResource(label)) })
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryScrollableTabRow(selectedTabIndex = SECTIONS.indexOfFirst { it.first == section }, edgePadding = 8.dp) {
                SECTIONS.forEach { (value, label) -> Tab(selected = value == section, onClick = { section = value }, text = { Text(stringResource(label)) }) }
            }
            if (!state.online) InfoNote(stringResource(Res.string.catalog_offline), Res.drawable.ic_cloud_off)
            if (!state.loaded) return@Column
            when (section) {
                CatalogSection.Products -> Products(state, vm, onProduct)
                CatalogSection.Units -> Units(state.units, onUnit = { if (!it.isSystem && state.online) editingUnit = it })
                CatalogSection.Categories -> CategoryTreeList(
                    state.categoryTree,
                    state.online && !state.busy,
                    onEdit = { editingCategory = vm.categoryForm(it) },
                    onMove = vm::moveCategory,
                )
                else -> {
                    val kind = section.kind!!
                    NamedList(state.named[kind].orEmpty(), state.online && !state.busy, onEdit = { editingNamed = kind to it }, onMove = { id, up -> vm.move(kind, id, up) })
                }
            }
        }
    }

    editingCategory?.let { form ->
        val options = remember(form) { vm.categoryOptions() } ?: return@let
        CategorySheet(
            form,
            options,
            enabled = state.online && !state.busy,
            onSave = vm::saveCategory,
            onDismiss = { editingCategory = null },
            onDelete = form.id?.let { id ->
                {
                    editingCategory = null
                    vm.deleteNamed(NamedKind.Category, id)
                }
            },
        )
    }
    editingNamed?.let { (kind, item) ->
        NamedSheet(
            // Numa localização muda-se também o tipo de armazenamento, por isso não é só o nome.
            title = stringResource(
                when {
                    item == null -> kind.newLabel
                    kind == NamedKind.Location -> Res.string.location_edit
                    else -> Res.string.named_edit
                },
            ),
            item = item,
            // Só as localizações têm tipo de armazenamento.
            withStorage = kind == NamedKind.Location,
            onDismiss = { editingNamed = null },
            onSave = { name, storage ->
                editingNamed = null
                vm.saveNamed(kind, item?.id, name, storage)
            },
            onDelete = item?.let {
                {
                    editingNamed = null
                    vm.deleteNamed(kind, it.id)
                }
            },
        )
    }
    if (creatingUnit || editingUnit != null) {
        val unit = editingUnit
        UnitSheet(
            unit = unit,
            onDismiss = {
                creatingUnit = false
                editingUnit = null
            },
            onSave = {
                creatingUnit = false
                editingUnit = null
                vm.saveUnit(unit?.id, it)
            },
            onDelete = unit?.let {
                {
                    editingUnit = null
                    vm.deleteUnit(it.id)
                }
            },
        )
    }
}

@Composable
private fun Products(state: CatalogUi, vm: CatalogViewModel, onProduct: (String?) -> Unit) {
    ReadableList(Modifier.fillMaxSize(), bottom = FAB_CLEARANCE) {
        item {
            OutlinedTextField(
                value = state.query,
                onValueChange = vm::setQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text(stringResource(Res.string.catalog_search)) },
                leadingIcon = { Icon(painterResource(Res.drawable.ic_search), null) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
            )
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp)) {
                FilterChip(state.showArchived, onClick = vm::toggleArchived, label = { Text(stringResource(Res.string.catalog_archived)) })
            }
        }
        if (state.products.isEmpty()) item { Nothing() }
        // Por categoria, como a Despensa: a categoria já não se repete em cada linha.
        for (section in state.products) {
            item(key = "c-" + section.title) { SectionHeader(section.title ?: stringResource(Res.string.list_no_category)) }
            items(section.products, key = { it.id }) { product -> ProductRow(product, vm, onProduct) }
        }
    }
}

/**
 * Uma linha de um produto: a unidade, o mínimo (ou "manter sempre em casa") e, por baixo, as exceções
 * que ele faz ao que herda. As variedades ficam por baixo do pai, recolhíveis.
 */
@Composable
private fun ProductRow(product: ProductLine, vm: CatalogViewModel, onProduct: (String?) -> Unit) {
    val details = listOfNotNull(
        if (product.presence) stringResource(Res.string.catalog_presence) else product.unit?.let { displayUnitLabel(it) },
        product.minimum?.let { stringResource(Res.string.product_minimum, it.text()) },
        stringResource(Res.string.product_keep).takeIf { product.presence && product.keepInStock },
    )
    val exceptions = when {
        product.ownDue && product.ownPlace -> stringResource(Res.string.catalog_own_both)
        product.ownDue -> stringResource(Res.string.catalog_own_due)
        product.ownPlace -> stringResource(Res.string.catalog_own_place)
        else -> null
    }
    ListRow(
        leadingContent = { ProductThumb(product.id, product.name) },
        supportingContent = {
            Column {
                Text(details.joinToString(" · "))
                exceptions?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary) }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (product.archived) {
                    Tag(stringResource(Res.string.catalog_archived_tag), MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (product.varieties > 0) {
                    Tag(
                        pluralStringResource(Res.plurals.catalog_varieties, product.varieties, product.varieties),
                        MaterialTheme.colorScheme.surfaceContainerHighest,
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton({ vm.toggleExpanded(product.id) }) {
                        Icon(
                            painterResource(if (product.expanded) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more),
                            stringResource(if (product.expanded) Res.string.pantry_hide_varieties else Res.string.pantry_show_varieties),
                        )
                    }
                }
            }
        },
        modifier = Modifier.clickable { onProduct(product.id) }.then(if (product.variety) Modifier.padding(start = 32.dp) else Modifier),
    ) { Text(product.name) }
}

@Composable
private fun Units(units: List<UnitDto>, onUnit: (UnitDto) -> Unit) {
    val bases = units.filter { it.isBase }.associateBy { it.dimension }
    ReadableList(Modifier.fillMaxSize(), bottom = FAB_CLEARANCE) {
        items(units, key = { it.id }) { unit ->
            val base = bases[unit.dimension]
            val details = when {
                unit.dimension == null -> stringResource(Res.string.catalog_pack_unit)
                unit.isBase || base == null -> null
                else -> stringResource(Res.string.catalog_unit_factor, "1 ${unitLabel(unit)}", "${unit.toBase?.replace('.', ',')} ${unitLabel(base)}")
            }
            ListRow(
                supportingContent = details?.let { { Text(it) } },
                trailingContent = if (unit.isSystem) {
                    { Tag(stringResource(Res.string.catalog_system_unit), MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    null
                },
                modifier = Modifier.clickable { onUnit(unit) },
            ) { Text(unit.name) }
        }
    }
}

/** Uma lista com nome, pela ordem dela; as setas mudam a ordem. */
@Composable
private fun NamedList(items: List<NamedItemDto>, editable: Boolean, onEdit: (NamedItemDto) -> Unit, onMove: (String, Boolean) -> Unit) {
    ReadableList(Modifier.fillMaxSize(), bottom = FAB_CLEARANCE) {
        if (items.isEmpty()) item { Nothing() }
        itemsIndexed(items, key = { _, it -> it.id }) { i, item ->
            ListRow(
                trailingContent = {
                    Row {
                        IconButton({ onMove(item.id, true) }, enabled = editable && i > 0) {
                            Icon(painterResource(Res.drawable.ic_arrow_upward), stringResource(Res.string.named_up))
                        }
                        IconButton({ onMove(item.id, false) }, enabled = editable && i < items.lastIndex) {
                            Icon(painterResource(Res.drawable.ic_arrow_downward), stringResource(Res.string.named_down))
                        }
                    }
                },
                modifier = Modifier.clickable(enabled = editable) { onEdit(item) },
            ) {
                // Numa localização, o ícone do tipo antes do nome, nos três tipos, para os nomes ficarem alinhados.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item.storage?.let { storage ->
                        Icon(painterResource(placeIcon(storage)), stringResource(storageNames.getValue(storage)), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(item.name)
                }
            }
        }
    }
}

@Composable
private fun Nothing() {
    Text(stringResource(Res.string.catalog_nothing), Modifier.padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Uma localização, uma loja ou uma refeição do dia; [withStorage] mostra o tipo de armazenamento, só das localizações. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NamedSheet(
    title: String,
    item: NamedItemDto?,
    withStorage: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String?) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by rememberSaveable { mutableStateOf(item?.name.orEmpty()) }
    var storage by rememberSaveable { mutableStateOf(item?.storage ?: Storage.AMBIENT) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.named_name)) }, singleLine = true)
            if (withStorage) {
                Column {
                    Text(stringResource(Res.string.location_storage), style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(Res.string.location_storage_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Storage.all.forEach { option ->
                        FilterChip(
                            option == storage,
                            { storage = option },
                            label = { Text(stringResource(storageNames.getValue(option))) },
                            leadingIcon = { Icon(painterResource(placeIcon(option)), null, Modifier.size(18.dp)) },
                        )
                    }
                }
            }
            if (onDelete != null) Text(stringResource(Res.string.named_delete_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) TextButton(onDelete) { Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error) }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
                    Button({ onSave(name, storage.takeIf { withStorage }) }, enabled = name.isNotBlank()) { Text(stringResource(Res.string.save)) }
                }
            }
        }
    }
}

/**
 * Uma unidade da casa (docs/catalogo.md, Unidades da casa): uma embalagem, sem dimensão, ou uma
 * unidade de massa, volume ou contagem, com quanto vale na unidade base.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitSheet(unit: UnitDto?, onDismiss: () -> Unit, onSave: (UnitInput) -> Unit, onDelete: (() -> Unit)?) {
    var name by rememberSaveable { mutableStateOf(unit?.name.orEmpty()) }
    var plural by rememberSaveable { mutableStateOf(unit?.namePlural.orEmpty()) }
    var abbreviation by rememberSaveable { mutableStateOf(unit?.abbreviation.orEmpty()) }
    var dimension by rememberSaveable { mutableStateOf(unit?.dimension) }
    var factor by rememberSaveable { mutableStateOf(unit?.toBase?.replace('.', ',').orEmpty()) }
    val kinds = listOf(null to Res.string.unit_kind_pack, "mass" to Res.string.dimension_mass, "volume" to Res.string.dimension_volume, "count" to Res.string.dimension_count)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(stringResource(if (unit == null) Res.string.unit_new else Res.string.unit_edit), style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.unit_name)) }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(plural, { plural = it }, Modifier.weight(1f), label = { Text(stringResource(Res.string.unit_plural)) }, singleLine = true)
                OutlinedTextField(abbreviation, { abbreviation = it }, Modifier.weight(1f), label = { Text(stringResource(Res.string.unit_abbreviation)) }, singleLine = true)
            }
            Text(stringResource(Res.string.unit_kind), style = MaterialTheme.typography.labelLarge)
            ChipChoices(kinds.map { (value, label) -> value to stringResource(label) }, dimension) { dimension = it }
            if (dimension == null) {
                Text(stringResource(Res.string.unit_kind_pack_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val base = when (dimension) {
                    "mass" -> "g"
                    "volume" -> "ml"
                    else -> "un"
                }
                OutlinedTextField(
                    factor,
                    { factor = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.unit_factor) + " " + abbreviation.ifBlank { name }) },
                    suffix = { Text(base) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) TextButton(onDelete) { Text(stringResource(Res.string.unit_delete), color = MaterialTheme.colorScheme.error) }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
                    Button(
                        {
                            onSave(
                                UnitInput(
                                    name = name.trim(),
                                    namePlural = plural.trim().ifEmpty { null },
                                    abbreviation = abbreviation.trim().ifEmpty { null },
                                    dimension = dimension,
                                    toBase = if (dimension == null) null else factor.trim().replace(',', '.'),
                                    sortOrder = unit?.sortOrder ?: 0,
                                ),
                            )
                        },
                        enabled = name.isNotBlank() && (dimension == null || factor.isNotBlank()),
                    ) { Text(stringResource(Res.string.save)) }
                }
            }
        }
    }
}
