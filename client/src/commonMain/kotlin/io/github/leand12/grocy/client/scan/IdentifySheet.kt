package io.github.leand12.grocy.client.scan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.catalog.CategoryForm
import io.github.leand12.grocy.client.catalog.CategorySheet
import io.github.leand12.grocy.client.data.CodeLookup
import io.github.leand12.grocy.client.data.OffLookup
import io.github.leand12.grocy.client.recipes.ProductPickerSheet
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.days
import io.github.leand12.grocy.client.resources.days_count
import io.github.leand12.grocy.client.resources.dimension_count
import io.github.leand12.grocy.client.resources.dimension_mass
import io.github.leand12.grocy.client.resources.dimension_volume
import io.github.leand12.grocy.client.resources.ic_add_circle
import io.github.leand12.grocy.client.resources.ic_link
import io.github.leand12.grocy.client.resources.ic_search
import io.github.leand12.grocy.client.resources.identify_add_here
import io.github.leand12.grocy.client.resources.identify_create
import io.github.leand12.grocy.client.resources.identify_create_text
import io.github.leand12.grocy.client.resources.identify_failed
import io.github.leand12.grocy.client.resources.identify_image
import io.github.leand12.grocy.client.resources.identify_off
import io.github.leand12.grocy.client.resources.identify_off_disabled
import io.github.leand12.grocy.client.resources.identify_off_not_found
import io.github.leand12.grocy.client.resources.identify_off_unavailable
import io.github.leand12.grocy.client.resources.identify_question
import io.github.leand12.grocy.client.resources.identify_question_text
import io.github.leand12.grocy.client.resources.identify_title
import io.github.leand12.grocy.client.resources.inherit
import io.github.leand12.grocy.client.resources.inherited_default
import io.github.leand12.grocy.client.resources.inherited_from
import io.github.leand12.grocy.client.resources.new_product_create
import io.github.leand12.grocy.client.resources.new_product_dimension
import io.github.leand12.grocy.client.resources.new_product_due
import io.github.leand12.grocy.client.resources.new_product_due_help
import io.github.leand12.grocy.client.resources.new_product_due_invalid
import io.github.leand12.grocy.client.resources.new_product_location
import io.github.leand12.grocy.client.resources.new_product_name
import io.github.leand12.grocy.client.resources.new_product_name_help
import io.github.leand12.grocy.client.resources.new_product_text
import io.github.leand12.grocy.client.resources.new_product_text_plain
import io.github.leand12.grocy.client.resources.new_product_title
import io.github.leand12.grocy.client.resources.no_due
import io.github.leand12.grocy.client.resources.product_category
import io.github.leand12.grocy.client.resources.product_choose_parent
import io.github.leand12.grocy.client.resources.product_created_short
import io.github.leand12.grocy.client.resources.product_no_parent
import io.github.leand12.grocy.client.resources.product_none
import io.github.leand12.grocy.client.resources.product_parent
import io.github.leand12.grocy.client.resources.rule_location_none
import io.github.leand12.grocy.client.stock.SheetItemColors
import io.github.leand12.grocy.client.ui.CategoryField
import io.github.leand12.grocy.client.ui.ChipChoices
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.LocalMessages
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Um código que a casa não conhece (docs/fluxos.md, percurso 3). [onIdentified] recebe o produto e o
 * código já criado: em casa abre a ficha, na lista abre o painel do preço, e em "O que entrou" associa.
 */
@Composable
fun IdentifySheet(
    code: String,
    onIdentified: (CodeLookup.Known) -> Unit,
    onDismiss: () -> Unit,
    vm: IdentifyViewModel = koinViewModel(key = "identify-$code") { parametersOf(IdentifyRequest(code)) },
) {
    IdentifyPanel(vm, onIdentified = onIdentified, onCreated = { _, _ -> }, onDismiss = onDismiss)
}

/**
 * Um produto novo, sem código, onde se escolhe um e ele não existe (docs/fluxos.md, Criar onde se
 * escolhe): o mesmo formulário de um código desconhecido, já com o [name] escrito. [onCreated] recebe o
 * id, e o aviso diz que foi criado.
 */
@Composable
fun NewProductSheet(
    name: String,
    onCreated: (String) -> Unit,
    onDismiss: () -> Unit,
    vm: IdentifyViewModel = koinViewModel(key = "new-product-$name") { parametersOf(IdentifyRequest(code = null, name = name)) },
) {
    val messages = LocalMessages.current
    IdentifyPanel(vm, onIdentified = {}, onCreated = { id, created ->
        messages.show(getString(Res.string.product_created_short, created))
        onCreated(id)
    }, onDismiss = onDismiss)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IdentifyPanel(
    vm: IdentifyViewModel,
    onIdentified: (CodeLookup.Known) -> Unit,
    onCreated: suspend (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is IdentifyEvent.Identified -> onIdentified(event.known)
                is IdentifyEvent.Created -> onCreated(event.productId, event.name)
                IdentifyEvent.Failed -> failed = true
            }
        }
    }
    // O painel abre inteiro: tem um campo de pesquisa e, ao criar, um formulário.
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (failed) InfoNote(stringResource(Res.string.identify_failed), modifier = Modifier)
            when (state.step) {
                IdentifyStep.Pick -> Pick(state, vm)
                IdentifyStep.Create -> Create(state, vm, onDismiss)
            }
        }
    }
}

@Composable
private fun Pick(state: IdentifyUi, vm: IdentifyViewModel) {
    Text(stringResource(Res.string.identify_title), style = MaterialTheme.typography.headlineSmall)
    Text(state.code.orEmpty(), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    state.suggestion?.let { suggestion ->
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(suggestion.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
                val details = listOfNotNull(suggestion.brand, suggestion.quantity).joinToString(" · ")
                if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(Res.string.identify_off), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    when (state.problem) {
        OffLookup.NotFound -> InfoNote(stringResource(Res.string.identify_off_not_found), modifier = Modifier)
        OffLookup.Disabled -> InfoNote(stringResource(Res.string.identify_off_disabled), modifier = Modifier)
        OffLookup.Unavailable -> InfoNote(stringResource(Res.string.identify_off_unavailable), modifier = Modifier)
        else -> Unit
    }
    Text(stringResource(Res.string.identify_question), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(Res.string.identify_question_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(
        value = state.query,
        onValueChange = vm::setQuery,
        modifier = Modifier.fillMaxWidth(),
        leadingIcon = { Icon(painterResource(Res.drawable.ic_search), null) },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        enabled = !state.busy,
    )
    state.matches.forEach { product ->
        ListItem(
            headlineContent = { Text(product.name) },
            supportingContent = { Text(stringResource(Res.string.identify_add_here)) },
            leadingContent = { Icon(painterResource(Res.drawable.ic_link), null) },
            colors = SheetItemColors,
            modifier = Modifier.clickable(enabled = !state.busy) { vm.pick(product.id) },
        )
    }
    if (state.query.isNotBlank()) {
        ListItem(
            headlineContent = { Text(stringResource(Res.string.identify_create, state.query.trim())) },
            supportingContent = { Text(stringResource(Res.string.identify_create_text)) },
            leadingContent = { Icon(painterResource(Res.drawable.ic_add_circle), null) },
            colors = SheetItemColors,
            modifier = Modifier.clickable(enabled = !state.busy, onClick = vm::startCreate),
        )
    }
    ImageChoice(state, vm)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun Create(state: IdentifyUi, vm: IdentifyViewModel, onDismiss: () -> Unit) {
    Text(stringResource(Res.string.new_product_title), style = MaterialTheme.typography.headlineSmall)
    val pack = state.suggestion?.let { listOfNotNull(it.brand, it.quantity).joinToString(" · ") }?.takeIf { it.isNotEmpty() }
    Text(
        if (pack != null) stringResource(Res.string.new_product_text, pack) else stringResource(Res.string.new_product_text_plain),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = state.name,
        onValueChange = vm::setName,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(Res.string.new_product_name)) },
        supportingText = { Text(stringResource(Res.string.new_product_name_help)) },
        singleLine = true,
    )
    // A categoria ou o pai dão a validade e o sítio por herança (docs/catalogo.md, Valores herdados).
    var choosingParent by remember { mutableStateOf(false) }
    Text(stringResource(Res.string.product_parent), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(state.parentId == null, onClick = { vm.setParent(null) }, label = { Text(stringResource(Res.string.product_no_parent)) })
        state.parentName?.let { name -> FilterChip(true, onClick = { choosingParent = true }, label = { Text(name) }) }
        TextButton({ choosingParent = true }) { Text(stringResource(Res.string.product_choose_parent)) }
    }
    if (choosingParent) {
        ProductPickerSheet(state.parents, onDismiss = { choosingParent = false }) { id ->
            vm.setParent(id)
            choosingParent = false
        }
    }
    if (state.parentId == null) {
        // Uma categoria que ainda não existe cria-se aqui (docs/fluxos.md, Criar onde se escolhe).
        var creatingCategory by remember { mutableStateOf(false) }
        CategoryField(
            stringResource(Res.string.product_category),
            state.categories,
            state.categoryId,
            stringResource(Res.string.product_none),
            onSelect = vm::setCategory,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.busy,
            onCreate = { creatingCategory = true },
        )
        if (creatingCategory) {
            remember { vm.categoryOptions() }?.let { options ->
                CategorySheet(CategoryForm(), options, enabled = !state.busy, onSave = vm::createCategory, onDismiss = { creatingCategory = false })
            }
        }
        Text(stringResource(Res.string.new_product_dimension), style = MaterialTheme.typography.labelLarge)
        val dimensions = listOf("mass" to Res.string.dimension_mass, "volume" to Res.string.dimension_volume, "count" to Res.string.dimension_count)
        ChipChoices(dimensions.map { (dimension, label) -> dimension to stringResource(label) }, state.dimension, onSelect = vm::setDimension)
    }
    if (state.locations.isNotEmpty()) {
        Text(stringResource(Res.string.new_product_location), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(state.locationId == null, onClick = { vm.setLocation(null) }, label = { Text(stringResource(Res.string.inherit)) })
            state.locations.forEach { location ->
                FilterChip(state.locationId == location.id, onClick = { vm.setLocation(location.id) }, label = { Text(location.name) })
            }
        }
        if (state.locationId == null) {
            val place = state.locationHint.value ?: stringResource(Res.string.rule_location_none).lowercase()
            Text(inherited(place, state.locationHint.from), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val inheritedDays = state.dueHint.value?.let { pluralStringResource(Res.plurals.days_count, it, it) } ?: stringResource(Res.string.no_due).lowercase()
    OutlinedTextField(
        value = state.dueDays,
        onValueChange = vm::setDueDays,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(Res.string.new_product_due)) },
        suffix = { Text(stringResource(Res.string.days)) },
        supportingText = {
            Text(
                when {
                    state.dueInvalid -> stringResource(Res.string.new_product_due_invalid)
                    state.dueDays.isBlank() -> inherited(inheritedDays, state.dueHint.from)
                    else -> stringResource(Res.string.new_product_due_help)
                },
            )
        },
        isError = state.dueInvalid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
    ImageChoice(state, vm)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        // Sem código, não há pergunta para onde voltar.
        if (state.code == null) {
            TextButton(onDismiss, enabled = !state.busy) { Text(stringResource(Res.string.cancel)) }
        } else {
            TextButton(vm::back, enabled = !state.busy) { Text(stringResource(Res.string.back)) }
        }
        Button(vm::create, enabled = !state.busy && state.name.isNotBlank()) { Text(stringResource(Res.string.new_product_create)) }
    }
}

/** Só aparece se o Open Food Facts tiver imagem da embalagem. */
@Composable
private fun ImageChoice(state: IdentifyUi, vm: IdentifyViewModel) {
    if (state.suggestion?.imageUrl == null) return
    Row(Modifier.fillMaxWidth().clickable(onClick = vm::toggleImage), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(state.importImage, onCheckedChange = { vm.toggleImage() })
        Text(stringResource(Res.string.identify_image))
    }
}

/** "Herda 30 dias, de Tubérculos", ou "por omissão" quando ninguém o define. */
@Composable
private fun inherited(value: String, from: String?): String =
    if (from != null) stringResource(Res.string.inherited_from, value, from) else stringResource(Res.string.inherited_default, value)
