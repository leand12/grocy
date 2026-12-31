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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.data.OffLookup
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
import io.github.leand12.grocy.client.resources.barcode_off_found
import io.github.leand12.grocy.client.resources.barcode_off_searching
import io.github.leand12.grocy.client.resources.barcode_off_unavailable
import io.github.leand12.grocy.client.resources.barcode_pack
import io.github.leand12.grocy.client.resources.barcode_taken_by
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
import io.github.leand12.grocy.client.resources.identify_image
import io.github.leand12.grocy.client.resources.identify_off_not_found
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
import io.github.leand12.grocy.client.resources.product_family_crumb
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
import io.github.leand12.grocy.client.resources.stock_open_hours
import io.github.leand12.grocy.client.resources.stock_thaw_hours
import io.github.leand12.grocy.client.resources.profile_field
import io.github.leand12.grocy.client.resources.profile_label_help
import io.github.leand12.grocy.client.resources.profile_label_rules
import io.github.leand12.grocy.client.resources.profile_opening_error
import io.github.leand12.grocy.client.resources.profile_opening_help
import io.github.leand12.grocy.client.resources.profile_opening_qty
import io.github.leand12.grocy.client.resources.save
import io.github.leand12.grocy.client.resources.variety_name_help
import io.github.leand12.grocy.client.stock.InstructionHours
import io.github.leand12.grocy.client.stock.SheetColumn
import io.github.leand12.grocy.client.stock.SheetItemColors
import io.github.leand12.grocy.client.stock.parse
import io.github.leand12.grocy.client.stock.rememberFullSheetState
import io.github.leand12.grocy.client.ui.MarkdownField
import io.github.leand12.grocy.client.ui.BusyButton
import io.github.leand12.grocy.client.ui.BusyContent
import io.github.leand12.grocy.client.ui.CategoryField
import io.github.leand12.grocy.client.ui.ChipChoices
import io.github.leand12.grocy.client.ui.Detail
import io.github.leand12.grocy.client.ui.Details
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
import io.github.leand12.grocy.client.ui.rememberCloseWhenDone
import io.github.leand12.grocy.client.ui.rememberLeave
import io.github.leand12.grocy.client.ui.rememberTapped
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.client.ui.unitLabel
import io.github.leand12.grocy.units.Quantity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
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
    // Os painéis ficam abertos, com a roda no botão, até o pedido acabar (docs/fluxos.md, Esperar pela rede).
    val closeWhenDone = rememberCloseWhenDone(vm.busy)
    // Arquivar ou apagar o produto: a roda fica no botão em que se tocou.
    var ending by rememberTapped<ProductEnd>(state.busy)
    // O "Guardar" do topo só roda quando foi ele: o código, a imagem ou arquivar usam o mesmo pedido a correr.
    var saving by rememberTapped<Unit>(state.busy)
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
                        {
                            saving = Unit
                            vm.save()
                        },
                        dirty = state.dirty,
                        busy = state.busy && saving != null,
                        modifier = Modifier.padding(end = 8.dp),
                        enabled = state.online && !state.busy && form.name.isNotBlank() && form.displayUnitId != null,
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
                        // Numa variedade, só o que a distingue: a família vem antes, como em todo o lado.
                        val family = state.parentName
                        OutlinedTextField(
                            form.name,
                            { value -> vm.update { it.copy(name = value) } },
                            Modifier.fillMaxWidth(),
                            label = { Text(stringResource(Res.string.product_name)) },
                            prefix = family?.let { { Text(stringResource(Res.string.product_family_crumb, it) + " ") } },
                            supportingText = {
                                Text(if (family != null) stringResource(Res.string.variety_name_help, family) else stringResource(Res.string.product_name_help))
                            },
                            singleLine = true,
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
                        // Raramente se usa: fica escondida, a não ser que o produto já tenha uma (docs/clientes.md, Catálogo).
                        Expander(stringResource(Res.string.product_description), initiallyOpen = form.description.isNotBlank()) {
                            MarkdownField(
                                form.description,
                                { value -> vm.update { it.copy(description = value) } },
                                Modifier.fillMaxWidth(),
                                minLines = 3,
                            )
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
                                    busy = state.busy,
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
                            OutlinedButton({
                                ending = ProductEnd.Archive
                                vm.toggleArchived()
                            }, enabled = editable) {
                                BusyContent(state.busy && ending == ProductEnd.Archive) {
                                    Text(stringResource(if (state.archived) Res.string.product_unarchive else Res.string.product_archive))
                                }
                            }
                            TextButton({
                                ending = ProductEnd.Delete
                                vm.delete()
                            }, enabled = editable) {
                                BusyContent(state.busy && ending == ProductEnd.Delete) { Text(stringResource(Res.string.product_delete), color = MaterialTheme.colorScheme.error) }
                            }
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
            CategorySheet(CategoryForm(), options, enabled = editable, onSave = vm::createCategory, onDismiss = { closeWhenDone { creatingCategory = false } }, busy = state.busy)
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
            vm::codeHint,
            // A imagem muda com o pull, depois de enviada: lê-se do estado, e não da linha aberta.
            imageId = line?.let { open -> state.barcodes.firstOrNull { it.barcode.id == open.barcode.id }?.barcode?.imageId },
            imageEnabled = editable,
            onImage = { bytes -> line?.let { vm.setImage(it.barcode.id, bytes) } },
            onImageFailed = vm::imageFailed,
            onDismiss = {
                closeWhenDone {
                    barcode = null
                    newBarcode = false
                }
            },
            onSave = { input, importImage ->
                vm.saveBarcode(line?.barcode?.id, input, importImage)
                closeWhenDone {
                    barcode = null
                    newBarcode = false
                }
            },
            onDelete = line?.let {
                {
                    vm.deleteBarcode(it.barcode.id)
                    closeWhenDone { barcode = null }
                }
            },
            busy = state.busy,
        )
    }
    if (newConversion || conversion != null) {
        val line = conversion
        ConversionSheet(
            line,
            if (line != null) listOf(line.unit) else state.conversionUnits,
            state.baseUnit,
            onDismiss = {
                closeWhenDone {
                    conversion = null
                    newConversion = false
                }
            },
            onSave = { unitId, unitQty, baseQty ->
                vm.saveConversion(unitId, unitQty, baseQty)
                closeWhenDone {
                    conversion = null
                    newConversion = false
                }
            },
            onDelete = line?.let {
                {
                    vm.deleteConversion(it.unit.id)
                    closeWhenDone { conversion = null }
                }
            },
            busy = state.busy,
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
        // O "·" só junta o que é uma coisa só, o nome da embalagem (docs/fluxos.md, Os detalhes de uma linha); a conservação
        // e as instruções são outros detalhes, ao lado, como nas linhas dos lotes.
        val name = listOfNotNull(line.barcode.brand, line.barcode.label, line.pack?.text()).joinToString(" · ")
        val details = listOfNotNull(
            name.ifEmpty { null }?.let { Detail(it) },
            line.barcode.profileKey?.let { Detail(profileName(it)) },
            Detail(stringResource(Res.string.profile_label_rules)).takeIf {
                line.barcode.afterOpenHours != null || line.barcode.afterThawHours != null || line.barcode.openingQty != null
            },
        )
        ListRow(
            supportingContent = if (details.isEmpty()) null else ({ Details(details) }),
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
    codeHint: suspend (String) -> CodeHint?,
    imageId: String?,
    imageEnabled: Boolean,
    onImage: (ByteArray?) -> Unit,
    onImageFailed: () -> Unit,
    onDismiss: () -> Unit,
    /** O código e, num código novo, se se importa a imagem do Open Food Facts. */
    onSave: (BarcodeInput, Boolean) -> Unit,
    onDelete: (() -> Unit)?,
    busy: Boolean,
) {
    var code by rememberSaveable { mutableStateOf(line?.barcode?.code.orEmpty()) }
    var brand by rememberSaveable { mutableStateOf(line?.barcode?.brand.orEmpty()) }
    var label by rememberSaveable { mutableStateOf(line?.barcode?.label.orEmpty()) }
    var pack by rememberSaveable { mutableStateOf(line?.packInDisplay?.display().orEmpty()) }
    var profileKey by rememberSaveable { mutableStateOf(line?.barcode?.profileKey) }
    var afterOpen by rememberSaveable { mutableStateOf(line?.barcode?.afterOpenHours?.toString().orEmpty()) }
    var afterThaw by rememberSaveable { mutableStateOf(line?.barcode?.afterThawHours?.toString().orEmpty()) }
    var opening by rememberSaveable { mutableStateOf(line?.barcode?.openingQty?.replace('.', ',').orEmpty()) }
    fun isFrozen(profile: String?) = Profiles.get(profile ?: productProfileKey)?.defaultStorage == Storage.FREEZER
    val frozen = isFrozen(profileKey)
    // O conteúdo como estava antes de entrar ou sair do congelador: voltar atrás repõe-no, em vez de converter
    // outra vez o que já foi arredondado (400 g → 2,667 un → 400,05 g). Escrever no campo esquece-o.
    var before by rememberSaveable { mutableStateOf<String?>(null) }
    fun setProfile(key: String?) {
        val nextFrozen = isFrozen(key)
        if (nextFrozen != frozen) {
            val converted = before ?: repack(pack, nextFrozen)?.display()
            before = pack
            if (converted != null) pack = converted
        }
        profileKey = key
    }

    // Um código novo procura-se no Open Food Facts ao sair do campo (docs/open-food-facts.md, No formulário do
    // produto). [looked] é o último código procurado: a resposta só vale enquanto o campo o tiver.
    var looked by rememberSaveable { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf<CodeHint?>(null) }
    var importImage by rememberSaveable { mutableStateOf(true) }
    // O conteúdo que o Open Food Facts preencheu, como ficou no campo, e o exato, na unidade base.
    var offPack by rememberSaveable { mutableStateOf<String?>(null) }
    var offPackBase by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf<Job?>(null) }
    fun lookUp() {
        val clean = code.trim()
        if (line != null || clean.isEmpty() || clean == looked) return
        looked = clean
        search?.cancel()
        search = scope.launch {
            hint = CodeHint.Searching
            val result = codeHint(clean)
            hint = result
            val suggestion = ((result as? CodeHint.Off)?.lookup as? OffLookup.Found)?.suggestion
            if (suggestion == null || code.trim() != clean) return@launch
            // Só nos campos vazios, para não apagar o que já se escreveu.
            if (brand.isBlank()) suggestion.brand?.let { brand = it }
            // O conteúdo vem em g ou ml: só serve a um produto da mesma dimensão.
            val base = suggestion.packQty?.takeIf { suggestion.dimension == baseUnit?.dimension }
            if (pack.isBlank() && base != null) {
                val frozenNow = isFrozen(profileKey)
                val text = (if (frozenNow) parse(base) else repack(base, false))?.display() ?: return@launch
                pack = text
                before = null
                offPack = text.takeUnless { frozenNow }
                offPackBase = base
            }
        }
    }
    val shownHint = hint.takeIf { line == null && code.trim() == looked }
    val offImage = ((shownHint as? CodeHint.Off)?.lookup as? OffLookup.Found)?.suggestion?.imageUrl != null

    // Uma conversão de visualização pode arredondar. Guardar a marca ou as instruções não deve alterar o conteúdo.
    val packQty = when {
        pack.isBlank() -> null
        line != null && pack == line.packInDisplay?.display() && frozen == isFrozen(line.barcode.profileKey) ->
            line.barcode.packQty?.let(Quantity::parse)
        !frozen && pack == offPack -> offPackBase?.let(Quantity::parse)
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
                OutlinedTextField(
                    code,
                    { code = it.filterNot(Char::isWhitespace) },
                    Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) lookUp() },
                    label = { Text(stringResource(Res.string.barcode_code)) },
                    supportingText = codeHintText(shownHint)?.let { { Text(it) } },
                    isError = shownHint is CodeHint.Taken,
                    singleLine = true,
                    // O Enter, que é como acaba um leitor USB, passa ao campo seguinte, e por isso procura.
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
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
                ProfileField(stringResource(Res.string.profile_field), profileKey, Hint(productProfileKey, productName)) { key -> setProfile(key) }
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
                    InstructionHours(stringResource(Res.string.stock_open_hours), afterOpen) { afterOpen = it }
                    InstructionHours(stringResource(Res.string.stock_thaw_hours), afterThaw) { afterThaw = it }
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
                    ImageField(imageId, imageEnabled, onPicked = onImage, onRemove = { onImage(null) }, onFailed = onImageFailed, busy = busy)
                } else if (offImage) {
                    // Num código novo, a imagem do Open Food Facts importa-se depois de guardar, porque precisa do código.
                    Row(Modifier.fillMaxWidth().clickable { importImage = !importImage }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(importImage, onCheckedChange = { importImage = it })
                        Text(stringResource(Res.string.identify_image))
                    }
                }
                SheetButtons(onDismiss, {
                    onSave(
                        BarcodeInput(
                            code.trim(), brand.trim().ifEmpty { null }, label.trim().ifEmpty { null }, packQty?.toString(),
                            profileKey = profileKey,
                            afterOpenHours = afterOpen.toIntOrNull(),
                            afterThawHours = afterThaw.toIntOrNull(),
                            openingQty = openingQty?.toString(),
                        ),
                        offImage && importImage,
                    )
                }, code.isNotBlank() && !invalidPack && !invalidLabel, onDelete, Res.string.barcode_delete, busy)
            }
        }
    }
}

/** O que se diz por baixo do código novo; nada se o Open Food Facts estiver desligado nesta casa. */
@Composable
private fun codeHintText(hint: CodeHint?): String? = when (hint) {
    null -> null
    CodeHint.Searching -> stringResource(Res.string.barcode_off_searching)
    is CodeHint.Taken -> stringResource(Res.string.barcode_taken_by, hint.productName)
    is CodeHint.Off -> when (val lookup = hint.lookup) {
        is OffLookup.Found -> with(lookup.suggestion) { listOfNotNull(name, brand, quantity) }
            .joinToString(" · ").takeIf { it.isNotEmpty() }
            ?.let { stringResource(Res.string.barcode_off_found, it) }
        OffLookup.NotFound -> stringResource(Res.string.identify_off_not_found)
        OffLookup.Unavailable -> stringResource(Res.string.barcode_off_unavailable)
        OffLookup.Disabled -> null
    }
}

private fun invalidHours(value: String) = value.isNotBlank() && (value.toIntOrNull() ?: 0) <= 0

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
    busy: Boolean,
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
            SheetButtons(onDismiss, { unitId?.let { onSave(it, unitQty, baseQty) } }, unitId != null && baseQty.isNotBlank(), onDelete, Res.string.conversion_delete, busy)
        }
    }
}

/** O que acaba com o produto, nos botões do fim do formulário. */
private enum class ProductEnd { Archive, Delete }

/** Apagar, Cancelar e Guardar de um painel; enquanto o pedido corre ([busy]), a roda fica no botão em que se tocou. */
@Composable
private fun SheetButtons(onDismiss: () -> Unit, onSave: () -> Unit, canSave: Boolean, onDelete: (() -> Unit)?, deleteLabel: StringResource, busy: Boolean) {
    // true é apagar, false é guardar. O [busy] também é o da imagem do código, que não põe a roda aqui.
    var tapped by rememberTapped<Boolean>(busy)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onDelete != null) {
            TextButton({
                tapped = true
                onDelete()
            }, enabled = !busy) { BusyContent(busy && tapped == true) { Text(stringResource(deleteLabel), color = MaterialTheme.colorScheme.error) } }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
            BusyButton({
                tapped = false
                onSave()
            }, busy && tapped == false, stringResource(Res.string.save), enabled = canSave && !busy)
        }
    }
}

