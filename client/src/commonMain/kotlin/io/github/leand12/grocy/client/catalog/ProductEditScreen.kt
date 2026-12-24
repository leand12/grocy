package io.github.leand12.grocy.client.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.recipes.ProductPickerSheet
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.barcode_brand
import io.github.leand12.grocy.client.resources.barcode_code
import io.github.leand12.grocy.client.resources.barcode_delete
import io.github.leand12.grocy.client.resources.barcode_edit
import io.github.leand12.grocy.client.resources.barcode_image
import io.github.leand12.grocy.client.resources.barcode_label
import io.github.leand12.grocy.client.resources.barcode_label_hint
import io.github.leand12.grocy.client.resources.barcode_pack
import io.github.leand12.grocy.client.resources.barcode_storage
import io.github.leand12.grocy.client.resources.barcode_storage_help
import io.github.leand12.grocy.client.resources.barcode_storage_product
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.catalog_offline
import io.github.leand12.grocy.client.resources.conversion_delete
import io.github.leand12.grocy.client.resources.conversion_new
import io.github.leand12.grocy.client.resources.conversion_text
import io.github.leand12.grocy.client.resources.dimension_count
import io.github.leand12.grocy.client.resources.dimension_mass
import io.github.leand12.grocy.client.resources.dimension_volume
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_info
import io.github.leand12.grocy.client.resources.item_quantity
import io.github.leand12.grocy.client.resources.item_quantity_invalid
import io.github.leand12.grocy.client.resources.mode_presence
import io.github.leand12.grocy.client.resources.mode_quantity
import io.github.leand12.grocy.client.resources.new_product_dimension
import io.github.leand12.grocy.client.resources.product_add_barcode
import io.github.leand12.grocy.client.resources.product_add_conversion
import io.github.leand12.grocy.client.resources.product_archive
import io.github.leand12.grocy.client.resources.product_archived_note
import io.github.leand12.grocy.client.resources.product_barcodes
import io.github.leand12.grocy.client.resources.product_category
import io.github.leand12.grocy.client.resources.product_choose_parent
import io.github.leand12.grocy.client.resources.product_conversions
import io.github.leand12.grocy.client.resources.product_conversions_new
import io.github.leand12.grocy.client.resources.product_created
import io.github.leand12.grocy.client.resources.product_delete
import io.github.leand12.grocy.client.resources.product_description
import io.github.leand12.grocy.client.resources.product_display_unit
import io.github.leand12.grocy.client.resources.product_edit
import io.github.leand12.grocy.client.resources.product_has_varieties
import io.github.leand12.grocy.client.resources.product_image
import io.github.leand12.grocy.client.resources.product_image_help
import io.github.leand12.grocy.client.resources.product_keep_switch
import io.github.leand12.grocy.client.resources.product_min_stock
import io.github.leand12.grocy.client.resources.product_min_stock_help
import io.github.leand12.grocy.client.resources.product_mode
import io.github.leand12.grocy.client.resources.product_name
import io.github.leand12.grocy.client.resources.product_name_help
import io.github.leand12.grocy.client.resources.product_new
import io.github.leand12.grocy.client.resources.product_no_parent
import io.github.leand12.grocy.client.resources.product_none
import io.github.leand12.grocy.client.resources.product_parent
import io.github.leand12.grocy.client.resources.product_parent_fixed
import io.github.leand12.grocy.client.resources.product_saved
import io.github.leand12.grocy.client.resources.product_section_main
import io.github.leand12.grocy.client.resources.product_section_rules
import io.github.leand12.grocy.client.resources.product_section_stock
import io.github.leand12.grocy.client.resources.product_unarchive
import io.github.leand12.grocy.client.resources.profile_field
import io.github.leand12.grocy.client.resources.profile_hours
import io.github.leand12.grocy.client.resources.profile_hours_error
import io.github.leand12.grocy.client.resources.profile_label_help
import io.github.leand12.grocy.client.resources.profile_label_rules
import io.github.leand12.grocy.client.resources.profile_opening_error
import io.github.leand12.grocy.client.resources.profile_opening_help
import io.github.leand12.grocy.client.resources.profile_opening_qty
import io.github.leand12.grocy.client.resources.profile_review_open
import io.github.leand12.grocy.client.resources.profile_thaw
import io.github.leand12.grocy.client.resources.save
import io.github.leand12.grocy.client.stock.SheetColumn
import io.github.leand12.grocy.client.stock.SheetItemColors
import io.github.leand12.grocy.client.stock.parse
import io.github.leand12.grocy.client.stock.rememberFullSheetState
import io.github.leand12.grocy.client.ui.CategoryField
import io.github.leand12.grocy.client.ui.ChipChoices
import io.github.leand12.grocy.client.ui.Expander
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.ImageField
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.SaveButton
import io.github.leand12.grocy.client.ui.Thumb
import io.github.leand12.grocy.client.ui.display
import io.github.leand12.grocy.client.ui.displayUnitLabel
import io.github.leand12.grocy.client.ui.placeIcon
import io.github.leand12.grocy.client.ui.rememberLeave
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.client.ui.unitLabel
import io.github.leand12.grocy.units.Quantity
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Num ecrã largo, o formulário vai até aqui, em duas colunas; mais largo, lia-se mal. */
private val WIDE_FORM_WIDTH = 1040.dp

/** A partir desta largura, as secções ficam em duas colunas. */
private val TWO_COLUMNS = 840.dp

/**
 * O formulário de um produto (docs/catalogo.md, Produtos): o produto, e depois de criado os códigos
 * de barras e as conversões. [onCreated] abre o produto acabado de criar, para lhe juntar os códigos.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProductEditScreen(
    route: ProductEditRoute,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    vm: ProductEditViewModel = koinViewModel(key = route.toString()) { parametersOf(route) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val messages = LocalMessages.current
    val snackbar = messages.host
    var barcode by remember { mutableStateOf<BarcodeLine?>(null) }
    var newBarcode by remember { mutableStateOf(false) }
    var conversion by remember { mutableStateOf<ConversionLine?>(null) }
    var newConversion by remember { mutableStateOf(false) }
    var choosingParent by remember { mutableStateOf(false) }
    var creatingCategory by remember { mutableStateOf(false) }
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is ProductEditEvent.Message -> snackbar.showSnackbar(event.name?.let { getString(event.message, it) } ?: getString(event.message))
                // Guardar volta ao ecrã de onde se veio, e o aviso aparece lá (docs/fluxos.md, Regras comuns).
                is ProductEditEvent.Saved -> {
                    messages.show(getString(Res.string.product_saved, event.name))
                    onBack()
                }
                is ProductEditEvent.Created -> {
                    messages.show(getString(Res.string.product_created, event.name))
                    onCreated(event.id)
                }
                ProductEditEvent.Deleted -> onBack()
            }
        }
    }
    val form = state.form
    val editable = state.online && !state.busy
    val leave = rememberLeave(state.dirty, onBack)
    // Acabado de criar, o formulário desce até às embalagens, que é o passo seguinte.
    val packsView = remember { BringIntoViewRequester() }
    LaunchedEffect(state.loaded) {
        if (route.created && state.loaded) {
            withFrameNanos {}
            packsView.bringIntoView()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isNew) Res.string.product_new else Res.string.product_edit)) },
                navigationIcon = { IconAction(Res.drawable.ic_arrow_back, Res.string.back, leave) },
                actions = {
                    SaveButton(
                        vm::save,
                        dirty = state.dirty,
                        busy = state.busy,
                        modifier = Modifier.padding(end = 8.dp),
                        enabled = state.online && form.name.isNotBlank() && form.displayUnitId != null,
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        if (!state.loaded) return@Scaffold
        Box(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            BoxWithConstraints(Modifier.widthIn(max = WIDE_FORM_WIDTH).fillMaxWidth().padding(16.dp)) {
                val twoColumns = maxWidth >= TWO_COLUMNS
                val main = @Composable {
                    FormSection(stringResource(Res.string.product_section_main)) {
                        OutlinedTextField(
                            form.name,
                            { value -> vm.update { it.copy(name = value) } },
                            Modifier.fillMaxWidth(),
                            label = { Text(stringResource(Res.string.product_name)) },
                            supportingText = { Text(stringResource(Res.string.product_name_help)) },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            form.description,
                            { value -> vm.update { it.copy(description = value) } },
                            Modifier.fillMaxWidth(),
                            label = { Text(stringResource(Res.string.product_description)) },
                        )
                        // A variedade de um pai (docs/catalogo.md, Variedades): usa a categoria, a dimensão e a maneira de contar dele.
                        Label(Res.string.product_parent)
                        if (state.hasVarieties) {
                            Text(stringResource(Res.string.product_has_varieties), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FilterChip(form.parentId == null, { vm.setParent(null) }, label = { Text(stringResource(Res.string.product_no_parent)) })
                                state.parentName?.let { name -> FilterChip(true, { choosingParent = true }, label = { Text(name) }) }
                                TextButton({ choosingParent = true }) { Text(stringResource(Res.string.product_choose_parent)) }
                            }
                        }
                        if (form.parentId == null) {
                            CategoryField(
                                stringResource(Res.string.product_category),
                                state.categories,
                                form.categoryId,
                                stringResource(Res.string.product_none),
                                onSelect = vm::setCategory,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = editable,
                                onCreate = { creatingCategory = true },
                            )
                        } else {
                            val category = state.parentCategory ?: stringResource(Res.string.product_none).lowercase()
                            Text(stringResource(Res.string.product_parent_fixed, category), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                val stock = @Composable {
                    FormSection(stringResource(Res.string.product_section_stock)) {
                        if (form.parentId == null) {
                            Label(Res.string.new_product_dimension)
                            ChipChoices(
                                listOf("mass" to stringResource(Res.string.dimension_mass), "volume" to stringResource(Res.string.dimension_volume), "count" to stringResource(Res.string.dimension_count)),
                                form.dimension,
                                onSelect = vm::setDimension,
                            )
                            Label(Res.string.product_mode)
                            ChipChoices(listOf("quantity" to stringResource(Res.string.mode_quantity), "presence" to stringResource(Res.string.mode_presence)), form.stockMode) { mode ->
                                vm.update { it.copy(stockMode = mode) }
                            }
                        }
                        Label(Res.string.product_display_unit)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.displayUnits.forEach { unit ->
                                FilterChip(form.displayUnitId == unit.id, { vm.update { it.copy(displayUnitId = unit.id) } }, label = { Text(displayUnitLabel(unit)) })
                            }
                        }
                        if (form.stockMode == "quantity") {
                            OutlinedTextField(
                                form.minStock,
                                { value -> vm.update { it.copy(minStock = value) } },
                                Modifier.fillMaxWidth(),
                                label = { Text(stringResource(Res.string.product_min_stock)) },
                                suffix = state.displayUnit?.let { { Text(unitLabel(it)) } },
                                supportingText = { Text(stringResource(Res.string.product_min_stock_help)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                        } else {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(Res.string.product_keep_switch), Modifier.weight(1f))
                                Switch(form.keepInStock, { value -> vm.update { it.copy(keepInStock = value) } })
                            }
                        }
                    }
                }
                val rules = @Composable {
                    FormSection(stringResource(Res.string.product_section_rules), Arrangement.spacedBy(0.dp)) {
                        ProductPreservation(state, vm)
                    }
                }
                val packs = @Composable {
                    Column(Modifier.bringIntoViewRequester(packsView), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (state.isNew) {
                            InfoNote(stringResource(Res.string.product_conversions_new), Res.drawable.ic_info, Modifier)
                        } else {
                            FormSection(stringResource(Res.string.product_image)) {
                                ImageField(
                                    state.imageId,
                                    editable,
                                    onPicked = { vm.setImage(null, it) },
                                    onRemove = { vm.setImage(null, null) },
                                    onFailed = vm::imageFailed,
                                )
                                Text(stringResource(Res.string.product_image_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            FormSection(stringResource(Res.string.product_barcodes)) {
                                Codes(state, editable, onEdit = { barcode = it }, onAdd = { newBarcode = true })
                            }
                            FormSection(stringResource(Res.string.product_conversions)) {
                                Conversions(state, editable, onEdit = { conversion = it }, onAdd = { newConversion = true })
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (!state.online) InfoNote(stringResource(Res.string.catalog_offline), Res.drawable.ic_cloud_off, Modifier)
                    if (state.archived) InfoNote(stringResource(Res.string.product_archived_note), Res.drawable.ic_info, Modifier)
                    // Num ecrã largo, duas colunas: o produto e o que herda à esquerda; o stock e as embalagens à direita.
                    if (twoColumns) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column(Modifier.weight(3f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                main()
                                rules()
                            }
                            Column(Modifier.weight(2f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                stock()
                                packs()
                            }
                        }
                    } else {
                        main()
                        stock()
                        rules()
                        packs()
                    }
                    if (!state.isNew) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(vm::toggleArchived, enabled = editable) {
                                Text(stringResource(if (state.archived) Res.string.product_unarchive else Res.string.product_archive))
                            }
                            TextButton(vm::delete, enabled = editable) { Text(stringResource(Res.string.product_delete), color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }

    if (choosingParent) {
        ProductPickerSheet(state.parents, onDismiss = { choosingParent = false }) { id ->
            vm.setParent(id)
            choosingParent = false
        }
    }
    if (creatingCategory) {
        remember { vm.categoryOptions() }?.let { options ->
            CategorySheet(CategoryForm(), options, enabled = editable, onSave = vm::createCategory, onDismiss = { creatingCategory = false })
        }
    }
    if (newBarcode || barcode != null) {
        val line = barcode
        BarcodeSheet(
            line,
            state.displayUnit,
            state.baseUnit,
            state.savedProfileKey,
            state.form.name.trim(),
            vm::repack,
            // A imagem muda com o pull, depois de enviada: lê-se do estado, e não da linha aberta.
            imageId = line?.let { open -> state.barcodes.firstOrNull { it.barcode.id == open.barcode.id }?.barcode?.imageId },
            imageEnabled = editable,
            onImage = { bytes -> line?.let { vm.setImage(it.barcode.id, bytes) } },
            onImageFailed = vm::imageFailed,
            onDismiss = {
                barcode = null
                newBarcode = false
            },
            onSave = { input ->
                barcode = null
                newBarcode = false
                vm.saveBarcode(line?.barcode?.id, input)
            },
            onDelete = line?.let {
                {
                    barcode = null
                    vm.deleteBarcode(it.barcode.id)
                }
            },
        )
    }
    if (newConversion || conversion != null) {
        val line = conversion
        ConversionSheet(
            line,
            if (line != null) listOf(line.unit) else state.conversionUnits,
            state.baseUnit,
            onDismiss = {
                conversion = null
                newConversion = false
            },
            onSave = { unitId, unitQty, baseQty ->
                conversion = null
                newConversion = false
                vm.saveConversion(unitId, unitQty, baseQty)
            },
            onDelete = line?.let {
                {
                    conversion = null
                    vm.deleteConversion(it.unit.id)
                }
            },
        )
    }
}

@Composable
private fun Label(text: StringResource) {
    Text(stringResource(text), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Uma secção do formulário: um cartão com o título e os campos. */
@Composable
private fun FormSection(title: String, arrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp), content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = arrangement) {
            Text(title, Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/** Os códigos de barras do produto, cada um com a marca e a embalagem. */
@Composable
private fun ColumnScope.Codes(state: ProductEditUi, editable: Boolean, onEdit: (BarcodeLine) -> Unit, onAdd: () -> Unit) {
    state.barcodes.forEach { line ->
        val details = listOfNotNull(
            line.barcode.brand,
            line.barcode.label,
            line.pack?.text(),
            line.barcode.storage?.let { stringResource(storageNames.getValue(it)).lowercase() },
            line.barcode.profileKey?.let { profileName(it) },
            if (line.barcode.afterOpenHours != null || line.barcode.afterThawHours != null || line.barcode.openingQty != null) {
                stringResource(Res.string.profile_label_rules)
            } else null,
        ).joinToString(" · ")
        ListRow(
            supportingContent = if (details.isEmpty()) null else ({ Text(details) }),
            leadingContent = { Thumb(line.barcode.imageId, line.barcode.brand ?: line.barcode.code) },
            colors = SheetItemColors,
            modifier = Modifier.clickable(enabled = editable) { onEdit(line) },
        ) { Text(line.barcode.code) }
    }
    OutlinedButton(onAdd, enabled = editable) {
        Icon(painterResource(Res.drawable.ic_add), null)
        Text(stringResource(Res.string.product_add_barcode), Modifier.padding(start = 8.dp))
    }
}

/** As conversões do produto: "1 pacote = 500 g", "250 ml = 120 g". */
@Composable
private fun ColumnScope.Conversions(state: ProductEditUi, editable: Boolean, onEdit: (ConversionLine) -> Unit, onAdd: () -> Unit) {
    state.conversions.forEach { line ->
        ListRow(
            colors = SheetItemColors,
            modifier = Modifier.clickable(enabled = editable) { onEdit(line) },
        ) { Text("${line.unitQty.display()} ${unitLabel(line.unit)} = ${line.base?.text().orEmpty()}") }
    }
    OutlinedButton(onAdd, enabled = editable && state.conversionUnits.isNotEmpty()) {
        Icon(painterResource(Res.drawable.ic_add), null)
        Text(stringResource(Res.string.product_add_conversion), Modifier.padding(start = 8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BarcodeSheet(
    line: BarcodeLine?,
    displayUnit: UnitDto?,
    baseUnit: UnitDto?,
    productProfileKey: String?,
    productName: String,
    repack: (String, Boolean) -> Quantity?,
    imageId: String?,
    imageEnabled: Boolean,
    onImage: (ByteArray?) -> Unit,
    onImageFailed: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (BarcodeInput) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var code by rememberSaveable { mutableStateOf(line?.barcode?.code.orEmpty()) }
    var brand by rememberSaveable { mutableStateOf(line?.barcode?.brand.orEmpty()) }
    var label by rememberSaveable { mutableStateOf(line?.barcode?.label.orEmpty()) }
    var pack by rememberSaveable { mutableStateOf(line?.packInDisplay?.display().orEmpty()) }
    var storage by rememberSaveable { mutableStateOf(line?.barcode?.storage) }
    var profileKey by rememberSaveable { mutableStateOf(line?.barcode?.profileKey) }
    var afterOpen by rememberSaveable { mutableStateOf(line?.barcode?.afterOpenHours?.toString().orEmpty()) }
    var afterThaw by rememberSaveable { mutableStateOf(line?.barcode?.afterThawHours?.toString().orEmpty()) }
    var opening by rememberSaveable { mutableStateOf(line?.barcode?.openingQty?.replace('.', ',').orEmpty()) }
    fun isFrozen(storage: String?, profile: String?) = (storage ?: Profiles.get(profile ?: productProfileKey)?.defaultStorage) == Storage.FREEZER
    val frozen = isFrozen(storage, profileKey)
    // O conteúdo como estava antes de entrar ou sair do congelador: voltar atrás repõe-no, em vez de converter
    // outra vez o que já foi arredondado (400 g → 2,667 un → 400,05 g). Escrever no campo esquece-o.
    var before by rememberSaveable { mutableStateOf<String?>(null) }
    fun setPreservation(place: String?, key: String?) {
        val nextFrozen = isFrozen(place, key)
        if (nextFrozen != frozen) {
            val converted = before ?: repack(pack, nextFrozen)?.display()
            before = pack
            if (converted != null) pack = converted
        }
        storage = place
        profileKey = key
    }

    // Uma conversão de visualização pode arredondar. Guardar a marca ou as instruções não deve alterar o conteúdo.
    val packQty = when {
        pack.isBlank() -> null
        line != null && pack == line.packInDisplay?.display() && frozen == isFrozen(line.barcode.storage, line.barcode.profileKey) ->
            line.barcode.packQty?.let(Quantity::parse)
        frozen -> parse(pack)
        else -> repack(pack, true)
    }
    val invalidPack = pack.isNotBlank() && (packQty == null || packQty <= Quantity.ZERO)
    val openingQty = parse(opening)
    val invalidOpening = opening.isNotBlank() &&
        (openingQty == null || openingQty <= Quantity.ZERO || packQty == null || packQty % openingQty != Quantity.ZERO)
    val invalidLabel = invalidOpening || invalidHours(afterOpen) || invalidHours(afterThaw)
    // Com a imagem, o painel fica alto: abre inteiro e desliza.
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetColumn {
                Text(stringResource(Res.string.barcode_edit), style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(code, { code = it.filterNot(Char::isWhitespace) }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.barcode_code)) }, singleLine = true)
                OutlinedTextField(brand, { brand = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.barcode_brand)) }, singleLine = true)
                OutlinedTextField(
                    label,
                    { label = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.barcode_label)) },
                    placeholder = { Text(stringResource(Res.string.barcode_label_hint)) },
                    singleLine = true,
                )
                // Um código segue o produto, como os valores herdados: "de Leite".
                ProfileField(stringResource(Res.string.profile_field), profileKey, Hint(productProfileKey, productName)) { key -> setPreservation(null, key) }
                // Mantém a opção de armazenamento das embalagens anteriores até se escolher um perfil.
                if (storage != null || (profileKey == null && productProfileKey == null)) {
                    Column {
                        Text(stringResource(Res.string.barcode_storage), style = MaterialTheme.typography.labelLarge)
                        Text(stringResource(Res.string.barcode_storage_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (listOf<String?>(null) + Storage.all).forEach { option ->
                            val name = option?.let { stringResource(storageNames.getValue(it)) } ?: stringResource(Res.string.barcode_storage_product)
                            FilterChip(option == storage, { setPreservation(option, profileKey) }, label = { Text(name) },
                                leadingIcon = option?.let { { Icon(painterResource(placeIcon(it)), null, Modifier.size(18.dp)) } })
                        }
                    }
                }
                OutlinedTextField(
                    pack,
                    {
                        pack = it
                        before = null
                    },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.barcode_pack)) },
                    suffix = (if (frozen) baseUnit else displayUnit)?.let { { Text(unitLabel(it)) } },
                    isError = invalidPack,
                    supportingText = if (invalidPack) ({ Text(stringResource(Res.string.item_quantity_invalid)) }) else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Expander(stringResource(Res.string.profile_label_rules), forceOpen = invalidLabel) {
                    Text(stringResource(Res.string.profile_label_help), style = MaterialTheme.typography.bodySmall)
                    LabelHours(Res.string.profile_review_open, afterOpen) { afterOpen = it }
                    LabelHours(Res.string.profile_thaw, afterThaw) { afterThaw = it }
                    if (baseUnit?.dimension == "mass" || baseUnit?.dimension == "volume") {
                        OutlinedTextField(
                            opening,
                            { opening = it },
                            Modifier.fillMaxWidth(),
                            label = { Text(stringResource(Res.string.profile_opening_qty)) },
                            suffix = { Text(unitLabel(baseUnit)) },
                            supportingText = { Text(stringResource(if (invalidOpening) Res.string.profile_opening_error else Res.string.profile_opening_help)) },
                            isError = invalidOpening,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    }
                }
                // Só num código que já existe: a imagem grava-se logo, à parte do "Guardar".
                if (line != null) {
                    Label(Res.string.barcode_image)
                    ImageField(imageId, imageEnabled, onPicked = onImage, onRemove = { onImage(null) }, onFailed = onImageFailed)
                }
                SheetButtons(onDismiss, {
                    onSave(
                        BarcodeInput(
                            code.trim(), brand.trim().ifEmpty { null }, label.trim().ifEmpty { null }, packQty?.toString(), storage,
                            profileKey = profileKey,
                            afterOpenHours = afterOpen.toIntOrNull(),
                            afterThawHours = afterThaw.toIntOrNull(),
                            openingQty = openingQty?.toString(),
                            updatePreservation = true,
                        ),
                    )
                }, code.isNotBlank() && !invalidPack && !invalidLabel, onDelete, Res.string.barcode_delete)
            }
        }
    }
}

private fun invalidHours(value: String) = value.isNotBlank() && (value.toIntOrNull() ?: 0) <= 0

@Composable
private fun LabelHours(label: StringResource, value: String, onChange: (String) -> Unit) {
    val invalid = invalidHours(value)
    OutlinedTextField(
        value,
        onChange,
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        suffix = { Text(stringResource(Res.string.profile_hours)) },
        supportingText = if (invalid) ({ Text(stringResource(Res.string.profile_hours_error)) }) else null,
        isError = invalid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

/** Uma conversão: quanto vale [unitQty] da unidade escolhida, na unidade base do produto. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ConversionSheet(
    line: ConversionLine?,
    units: List<UnitDto>,
    base: UnitDto?,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var unitId by rememberSaveable { mutableStateOf(line?.unit?.id ?: units.firstOrNull()?.id) }
    var unitQty by rememberSaveable { mutableStateOf(line?.unitQty?.display() ?: "1") }
    var baseQty by rememberSaveable { mutableStateOf(line?.base?.value?.display().orEmpty()) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(stringResource(Res.string.conversion_new), style = MaterialTheme.typography.headlineSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                units.forEach { unit -> FilterChip(unit.id == unitId, { unitId = unit.id }, label = { Text(unitLabel(unit)) }) }
            }
            val unit = units.firstOrNull { it.id == unitId }
            OutlinedTextField(
                unitQty,
                { unitQty = it },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.item_quantity)) },
                suffix = unit?.let { { Text(unitLabel(it)) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                baseQty,
                { baseQty = it },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.conversion_text, base?.let { unitLabel(it) }.orEmpty())) },
                suffix = base?.let { { Text(unitLabel(it)) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            SheetButtons(onDismiss, { unitId?.let { onSave(it, unitQty, baseQty) } }, unitId != null && baseQty.isNotBlank(), onDelete, Res.string.conversion_delete)
        }
    }
}

@Composable
private fun SheetButtons(onDismiss: () -> Unit, onSave: () -> Unit, canSave: Boolean, onDelete: (() -> Unit)?, deleteLabel: StringResource) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onDelete != null) TextButton(onDelete) { Text(stringResource(deleteLabel), color = MaterialTheme.colorScheme.error) }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
            Button(onSave, enabled = canSave) { Text(stringResource(Res.string.save)) }
        }
    }
}

