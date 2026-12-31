package io.github.leand12.grocy.client.recipes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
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
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.spokenName
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.catalog_search
import io.github.leand12.grocy.client.resources.delete
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_add_circle
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_arrow_downward
import io.github.leand12.grocy.client.resources.ic_arrow_upward
import io.github.leand12.grocy.client.resources.ic_close
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_info
import io.github.leand12.grocy.client.resources.identify_create
import io.github.leand12.grocy.client.resources.identify_create_text
import io.github.leand12.grocy.client.resources.ingredient_note
import io.github.leand12.grocy.client.resources.ingredient_note_hint
import io.github.leand12.grocy.client.resources.ingredient_qty_help
import io.github.leand12.grocy.client.resources.ingredient_remove
import io.github.leand12.grocy.client.resources.ingredient_section
import io.github.leand12.grocy.client.resources.ingredient_section_hint
import io.github.leand12.grocy.client.resources.item_quantity
import io.github.leand12.grocy.client.resources.named_down
import io.github.leand12.grocy.client.resources.named_up
import io.github.leand12.grocy.client.resources.product_none
import io.github.leand12.grocy.client.resources.recipe_add_ingredient
import io.github.leand12.grocy.client.resources.recipe_archive
import io.github.leand12.grocy.client.resources.recipe_archived_note
import io.github.leand12.grocy.client.resources.recipe_category
import io.github.leand12.grocy.client.resources.recipe_category_create
import io.github.leand12.grocy.client.resources.recipe_category_failed
import io.github.leand12.grocy.client.resources.recipe_category_new
import io.github.leand12.grocy.client.resources.recipe_category_new_name
import io.github.leand12.grocy.client.resources.recipe_created
import io.github.leand12.grocy.client.resources.recipe_delete
import io.github.leand12.grocy.client.resources.recipe_delete_text
import io.github.leand12.grocy.client.resources.recipe_delete_title
import io.github.leand12.grocy.client.resources.recipe_edit
import io.github.leand12.grocy.client.resources.recipe_edit_offline
import io.github.leand12.grocy.client.resources.recipe_failed
import io.github.leand12.grocy.client.resources.recipe_image
import io.github.leand12.grocy.client.resources.recipe_image_new
import io.github.leand12.grocy.client.resources.recipe_ingredients
import io.github.leand12.grocy.client.resources.recipe_minutes_field
import io.github.leand12.grocy.client.resources.recipe_minutes_suffix
import io.github.leand12.grocy.client.resources.recipe_name
import io.github.leand12.grocy.client.resources.recipe_new
import io.github.leand12.grocy.client.resources.recipe_no_ingredients
import io.github.leand12.grocy.client.resources.recipe_pick_product
import io.github.leand12.grocy.client.resources.recipe_qb
import io.github.leand12.grocy.client.resources.recipe_saved
import io.github.leand12.grocy.client.resources.recipe_servings
import io.github.leand12.grocy.client.resources.recipe_source
import io.github.leand12.grocy.client.resources.recipe_steps
import io.github.leand12.grocy.client.resources.recipe_unarchive
import io.github.leand12.grocy.client.resources.rule_check_label
import io.github.leand12.grocy.client.resources.rule_consume_label
import io.github.leand12.grocy.client.resources.rule_ignore_label
import io.github.leand12.grocy.client.scan.NewProductSheet
import io.github.leand12.grocy.client.ui.BusyContent
import io.github.leand12.grocy.client.ui.ChipChoices
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.ImageField
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.MarkdownField
import io.github.leand12.grocy.client.ui.ProductName
import io.github.leand12.grocy.client.ui.SaveButton
import io.github.leand12.grocy.client.ui.SectionHeader
import io.github.leand12.grocy.client.ui.familyName
import io.github.leand12.grocy.client.ui.rememberCloseWhenDone
import io.github.leand12.grocy.client.ui.rememberLeave
import io.github.leand12.grocy.client.ui.rememberTapped
import io.github.leand12.grocy.client.ui.unitLabel
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Os formulários ficam estreitos num ecrã largo: lê-se melhor. */
private val FORM_WIDTH = 720.dp

/**
 * Escrever uma receita (docs/receitas.md): os campos, os ingredientes pela ordem em que se usam e a
 * preparação em markdown. [onCreated] abre a receita acabada de criar; [onDeleted] volta às receitas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeEditScreen(
    route: RecipeEditRoute,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    onDeleted: () -> Unit,
    vm: RecipeEditViewModel = koinViewModel(key = route.toString()) { parametersOf(route) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val messages = LocalMessages.current
    val snackbar = messages.host
    var picking by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    // A pergunta de apagar fica aberta, com a roda no botão, até a receita ser apagada (docs/fluxos.md, Esperar pela rede).
    val closeWhenDone = rememberCloseWhenDone(vm.busy)
    var archiving by rememberTapped<Unit>(state.busy)
    // O "Guardar" do topo só roda quando foi ele: a imagem, arquivar e apagar usam o mesmo pedido a correr.
    var saving by rememberTapped<Unit>(state.busy)
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is RecipeEditEvent.Message -> snackbar.showSnackbar(getString(event.message))
                // Guardar volta à receita, e o aviso aparece lá (docs/fluxos.md, Regras comuns).
                is RecipeEditEvent.Saved -> {
                    messages.show(getString(Res.string.recipe_saved, event.name))
                    onBack()
                }
                is RecipeEditEvent.Created -> {
                    messages.show(getString(Res.string.recipe_created, event.name))
                    onCreated(event.id)
                }
                RecipeEditEvent.Deleted -> onDeleted()
            }
        }
    }
    val form = state.form
    val editable = state.online && !state.busy && !state.loading && !state.failed
    val leave = rememberLeave(state.dirty, onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isNew) Res.string.recipe_new else Res.string.recipe_edit)) },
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
                        enabled = state.online && !state.busy && !state.loading && !state.failed && form.name.isNotBlank(),
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        if (state.failed) {
            Box(Modifier.padding(padding)) { EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.recipe_failed)) }
            return@Scaffold
        }
        if (state.loading) return@Scaffold
        Box(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = FORM_WIDTH).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!state.online) InfoNote(stringResource(Res.string.recipe_edit_offline), Res.drawable.ic_cloud_off, Modifier)
                if (state.archived) InfoNote(stringResource(Res.string.recipe_archived_note), Res.drawable.ic_info, Modifier)
                OutlinedTextField(
                    form.name,
                    { value -> vm.update { it.copy(name = value) } },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.recipe_name)) },
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        form.servings,
                        { value -> vm.update { it.copy(servings = value) } },
                        Modifier.weight(1f),
                        label = { Text(stringResource(Res.string.recipe_servings)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    OutlinedTextField(
                        form.minutes,
                        { value -> vm.update { it.copy(minutes = value.filter(Char::isDigit)) } },
                        Modifier.weight(1f),
                        label = { Text(stringResource(Res.string.recipe_minutes_field)) },
                        suffix = { Text(stringResource(Res.string.recipe_minutes_suffix)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                CategoryField(state, editable, vm)
                OutlinedTextField(
                    form.sourceUrl,
                    { value -> vm.update { it.copy(sourceUrl = value) } },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.recipe_source)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                SectionHeader(stringResource(Res.string.recipe_image))
                if (state.isNew) {
                    Text(stringResource(Res.string.recipe_image_new), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    ImageField(state.imageId, editable, onPicked = vm::setImage, onRemove = { vm.setImage(null) }, onFailed = vm::imageFailed, busy = state.busy)
                }
                SectionHeader(stringResource(Res.string.recipe_ingredients))
                if (state.ingredients.isEmpty()) {
                    Text(stringResource(Res.string.recipe_no_ingredients), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.ingredients.forEachIndexed { i, ingredient ->
                    IngredientCard(ingredient, first = i == 0, last = i == state.ingredients.lastIndex, vm)
                }
                OutlinedButton({ picking = true }, enabled = editable) {
                    Icon(painterResource(Res.drawable.ic_add), null)
                    Text(stringResource(Res.string.recipe_add_ingredient), Modifier.padding(start = 8.dp))
                }
                SectionHeader(stringResource(Res.string.recipe_steps))
                MarkdownField(
                    form.instructions,
                    { value -> vm.update { it.copy(instructions = value) } },
                    Modifier.fillMaxWidth(),
                    minLines = 8,
                )
                if (!state.isNew) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({
                            archiving = Unit
                            vm.toggleArchived()
                        }, enabled = editable) {
                            BusyContent(state.busy && archiving != null) {
                                Text(stringResource(if (state.archived) Res.string.recipe_unarchive else Res.string.recipe_archive))
                            }
                        }
                        TextButton({ deleting = true }, enabled = editable) { Text(stringResource(Res.string.recipe_delete), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }

    if (deleting) {
        // Apagar não se desfaz, ao contrário do stock: pergunta-se antes.
        AlertDialog(
            onDismissRequest = { closeWhenDone { deleting = false } },
            title = { Text(stringResource(Res.string.recipe_delete_title, form.name)) },
            text = { Text(stringResource(Res.string.recipe_delete_text)) },
            confirmButton = {
                TextButton({
                    vm.delete()
                    closeWhenDone { deleting = false }
                }, enabled = !state.busy) { BusyContent(state.busy) { Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error) } }
            },
            dismissButton = { TextButton({ deleting = false }, enabled = !state.busy) { Text(stringResource(Res.string.cancel)) } },
        )
    }
    if (picking) {
        // Um produto que ainda não existe cria-se aqui (docs/fluxos.md, Criar onde se escolhe).
        ProductPickerSheet(
            state.products,
            onDismiss = { picking = false },
            onCreate = if (state.online) ({ name -> picking = false; creating = name }) else null,
        ) { productId ->
            picking = false
            vm.addIngredient(productId)
        }
    }
    creating?.let { name ->
        NewProductSheet(name, onCreated = { productId ->
            creating = null
            vm.addIngredient(productId)
        }, onDismiss = { creating = null })
    }
}

/**
 * A categoria da receita, que dá a secção dela nas Receitas: uma só, ou nenhuma. Como a loja de um lote, a que falta
 * cria-se aqui e fica escolhida (docs/fluxos.md, Criar onde se escolhe).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryField(state: RecipeEditUi, editable: Boolean, vm: RecipeEditViewModel) {
    var newCategory by rememberSaveable { mutableStateOf<String?>(null) }
    // A categoria nova a ser criada: a roda fica no "Criar".
    var adding by rememberTapped<Unit>(state.busy)
    val selected = state.form.categoryId
    Text(stringResource(Res.string.recipe_category), style = MaterialTheme.typography.labelLarge)
    if (state.categoriesFailed) {
        // A categoria que a receita tem fica, mesmo sem se ver o nome.
        Text(stringResource(Res.string.recipe_category_failed), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected == null, { vm.update { it.copy(categoryId = null) } }, label = { Text(stringResource(Res.string.product_none)) })
        state.categories.forEach { category ->
            FilterChip(category.id == selected, { vm.update { it.copy(categoryId = category.id) } }, label = { Text(category.name) })
        }
        if (newCategory == null) {
            AssistChip(
                { newCategory = "" },
                label = { Text(stringResource(Res.string.recipe_category_new)) },
                enabled = editable,
                leadingIcon = { Icon(painterResource(Res.drawable.ic_add), null, Modifier.size(18.dp)) },
            )
        }
    }
    newCategory?.let { name ->
        OutlinedTextField(
            value = name,
            onValueChange = { newCategory = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(Res.string.recipe_category_new_name)) },
            singleLine = true,
            trailingIcon = {
                TextButton({
                    adding = Unit
                    vm.createCategory(name.trim()) { newCategory = null }
                }, enabled = name.isNotBlank() && editable) {
                    BusyContent(state.busy && adding != null) { Text(stringResource(Res.string.recipe_category_create)) }
                }
            },
        )
    }
}

/** Um ingrediente: a quantidade e a unidade, a secção e a nota, e o que faz ao stock. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun IngredientCard(ingredient: EditedIngredient, first: Boolean, last: Boolean, vm: RecipeEditViewModel) {
    val form = ingredient.form
    val change = { block: (IngredientForm) -> IngredientForm -> vm.updateIngredient(form.key, block) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ingredient.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconAction(Res.drawable.ic_arrow_upward, Res.string.named_up, { vm.moveIngredient(form.key, up = true) }, enabled = !first)
                IconAction(Res.drawable.ic_arrow_downward, Res.string.named_down, { vm.moveIngredient(form.key, up = false) }, enabled = !last)
                IconAction(Res.drawable.ic_close, Res.string.ingredient_remove, { vm.removeIngredient(form.key) })
            }
            Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val unit = ingredient.units.firstOrNull { it.id == form.unitId }
                OutlinedTextField(
                    form.qty,
                    { value -> change { it.copy(qty = value) } },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.item_quantity)) },
                    placeholder = { Text(stringResource(Res.string.recipe_qb)) },
                    suffix = unit?.takeIf { form.qty.isNotBlank() }?.let { { Text(unitLabel(it)) } },
                    supportingText = { Text(stringResource(Res.string.ingredient_qty_help)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                if (form.qty.isNotBlank() && ingredient.units.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ingredient.units.forEach { option ->
                            FilterChip(option.id == form.unitId, { change { it.copy(unitId = option.id) } }, label = { Text(unitLabel(option)) })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        form.section,
                        { value -> change { it.copy(section = value) } },
                        Modifier.weight(1f),
                        label = { Text(stringResource(Res.string.ingredient_section)) },
                        placeholder = { Text(stringResource(Res.string.ingredient_section_hint)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        form.note,
                        { value -> change { it.copy(note = value) } },
                        Modifier.weight(1f),
                        label = { Text(stringResource(Res.string.ingredient_note)) },
                        placeholder = { Text(stringResource(Res.string.ingredient_note_hint)) },
                        singleLine = true,
                    )
                }
                val rules = listOf("consume" to Res.string.rule_consume_label, "check" to Res.string.rule_check_label, "ignore" to Res.string.rule_ignore_label)
                ChipChoices(rules.map { (rule, label) -> rule to stringResource(label) }, form.stockRule) { rule -> change { it.copy(stockRule = rule) } }
            }
        }
    }
}

/**
 * O produto de um ingrediente novo, ou de um item em texto livre: procura-se pelo nome, entre os que não
 * estão arquivados. [initialQuery] começa a pesquisa ("velas", o texto do item). Com [onCreate], a lista
 * acaba em "Criar «…»", com o texto da pesquisa, se nenhum produto tiver esse nome (docs/fluxos.md,
 * Criar onde se escolhe).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProductPickerSheet(
    products: List<ProductDto>,
    initialQuery: String = "",
    onDismiss: () -> Unit,
    onCreate: ((String) -> Unit)? = null,
    onPick: (String) -> Unit,
) {
    // As variedades com o nome da família: procurar "natural" não diz de quê, e procurar "licor" mostra o "Licor › Café".
    val house by koinInject<HouseStore>().house.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val text = query.trim().lowercase()
    val names = products.associate { it.id to spokenName(it.name, house?.familyName(it)).lowercase() }
    val found = products.filter { text in names.getValue(it.id) }.ifEmpty {
        // O texto de um item raramente é o nome do produto ("velas de aniversário"): basta uma das palavras.
        val words = text.split(' ').filter { it.length >= 3 }
        products.filter { product -> words.any { it in names.getValue(product.id) } }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.recipe_pick_product), style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.catalog_search)) }, singleLine = true)
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp).padding(bottom = 16.dp)) {
            items(found, key = { it.id }) { product ->
                ListRow(Modifier.clickable { onPick(product.id) }.padding(horizontal = 8.dp)) { ProductName(product, house) }
            }
            val name = query.trim()
            if (onCreate != null && name.isNotEmpty() && names.values.none { it == name.lowercase() }) {
                item(key = "create") {
                    ListRow(
                        supportingContent = { Text(stringResource(Res.string.identify_create_text)) },
                        leadingContent = { Icon(painterResource(Res.drawable.ic_add_circle), null) },
                        modifier = Modifier.clickable { onCreate(name) }.padding(horizontal = 8.dp),
                    ) { Text(stringResource(Res.string.identify_create, name)) }
                }
            }
        }
    }
}
