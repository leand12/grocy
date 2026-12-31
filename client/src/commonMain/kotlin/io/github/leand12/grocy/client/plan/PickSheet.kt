package io.github.leand12.grocy.client.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.RecipeFilter
import io.github.leand12.grocy.client.data.RecipeSection
import io.github.leand12.grocy.client.data.converter
import io.github.leand12.grocy.client.data.recipeSections
import io.github.leand12.grocy.client.recipes.servingsText
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.catalog_search
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_remove
import io.github.leand12.grocy.client.resources.item_quantity
import io.github.leand12.grocy.client.resources.list_no_category
import io.github.leand12.grocy.client.resources.pick_clear
import io.github.leand12.grocy.client.resources.pick_no_products
import io.github.leand12.grocy.client.resources.pick_no_recipes
import io.github.leand12.grocy.client.resources.pick_note
import io.github.leand12.grocy.client.resources.pick_note_hint
import io.github.leand12.grocy.client.resources.pick_other_product
import io.github.leand12.grocy.client.resources.pick_product
import io.github.leand12.grocy.client.resources.pick_recipes
import io.github.leand12.grocy.client.resources.pick_save_note
import io.github.leand12.grocy.client.resources.recipe_fewer
import io.github.leand12.grocy.client.resources.recipe_more
import io.github.leand12.grocy.client.resources.recipes_search
import io.github.leand12.grocy.client.resources.save
import io.github.leand12.grocy.client.stock.SheetItemColors
import io.github.leand12.grocy.client.stock.parse
import io.github.leand12.grocy.client.stock.rememberFullSheetState
import io.github.leand12.grocy.client.ui.BusyButton
import io.github.leand12.grocy.client.ui.BusyContent
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.ProductName
import io.github.leand12.grocy.client.ui.unitLabel
import io.github.leand12.grocy.plan.MealEntryInput
import io.github.leand12.grocy.recipes.RecipeSummaryDto
import io.github.leand12.grocy.units.Quantity
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** A partir de quantas receitas o painel tem pesquisa. */
private const val SEARCH_FROM = 8

/**
 * O que comer numa refeição: uma receita (por categoria, como nas Receitas), com as porções (começam nas da
 * receita), um produto, com a quantidade, ou uma nota. Com [onClear], a refeição pode ficar vazia (numa célula da
 * rotação). [onPick] recebe as entradas novas. Enquanto se gravam ([busy]), a roda fica no botão em que se tocou.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickSheet(
    title: String,
    text: String,
    recipes: List<RecipeSection>,
    onPick: (List<MealEntryInput>) -> Unit,
    onDismiss: () -> Unit,
    onClear: (() -> Unit)? = null,
    busy: Boolean = false,
) {
    var chosen by remember { mutableStateOf<RecipeSummaryDto?>(null) }
    var servings by remember { mutableStateOf(Quantity.ONE) }
    var note by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    // O botão em que se tocou, para a roda ficar nele enquanto se grava.
    var sent by remember { mutableStateOf<PickKind?>(null) }
    val pick = { kind: PickKind, entries: List<MealEntryInput> ->
        sent = kind
        onPick(entries)
    }
    val spinning = { kind: PickKind -> busy && sent == kind }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(Res.string.pick_recipes), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            if (recipes.isEmpty()) Text(stringResource(Res.string.pick_no_recipes), color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Com muitas receitas, procura-se pelo nome ou pela categoria, com as regras da lista das Receitas.
            if (recipes.sumOf { it.recipes.size } > SEARCH_FROM) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.recipes_search)) }, singleLine = true)
            }
            val shown = remember(recipes, query) {
                recipeSections(recipes.flatMap { it.recipes }, recipes.mapNotNull { it.category }, RecipeFilter(query = query))
            }
            shown.forEach { section ->
                if (section.titled) {
                    Text(
                        section.category?.name ?: stringResource(Res.string.list_no_category),
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                section.recipes.forEach { recipe ->
                    val selected = chosen?.id == recipe.id
                    ListRow(
                        supportingContent = { Text(servingsText(Quantity.parse(recipe.servings))) },
                        colors = if (selected) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else SheetItemColors,
                        modifier = Modifier.clickable {
                            chosen = recipe
                            servings = Quantity.parse(recipe.servings)
                        },
                    ) { Text(recipe.name) }
                }
            }
            chosen?.let { recipe ->
                // Escolhida a receita, acertam-se as porções e guarda-se.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconAction(Res.drawable.ic_remove, Res.string.recipe_fewer, { if (servings > Quantity.ONE) servings -= Quantity.ONE }, outlined = true)
                    Text(servingsText(servings), Modifier.padding(horizontal = 16.dp).weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconAction(Res.drawable.ic_add, Res.string.recipe_more, { servings += Quantity.ONE }, outlined = true)
                }
                BusyButton(
                    { pick(PickKind.Recipe, listOf(MealEntryInput("recipe", recipeId = recipe.id, servings = servings.toString()))) },
                    spinning(PickKind.Recipe),
                    stringResource(Res.string.save),
                    Modifier.fillMaxWidth(),
                    enabled = !busy,
                )
            }
            ProductPick(busy, spinning(PickKind.Product)) { pick(PickKind.Product, it) }
            val saveNote = { if (note.isNotBlank() && !busy) pick(PickKind.Note, listOf(MealEntryInput("note", note = note.trim()))) }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                label = { Text(stringResource(Res.string.pick_note)) },
                placeholder = { Text(stringResource(Res.string.pick_note_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { saveNote() }),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                if (onClear != null) {
                    TextButton({
                        sent = PickKind.Clear
                        onClear()
                    }, enabled = !busy) { BusyContent(spinning(PickKind.Clear)) { Text(stringResource(Res.string.pick_clear), color = MaterialTheme.colorScheme.error) } }
                }
                FilledTonalButton(saveNote, enabled = note.isNotBlank() && !busy) { BusyContent(spinning(PickKind.Note)) { Text(stringResource(Res.string.pick_save_note)) } }
            }
        }
    }
}

/** O que se gravou no painel: a receita, o produto, a nota, ou a refeição vazia. */
private enum class PickKind { Recipe, Product, Note, Clear }

/**
 * Um produto como refeição (o iogurte ao lanche): procura-se pelo nome e escreve-se a quantidade, numa
 * unidade que converta para ele. A quantidade é obrigatória (docs/plano.md, Entradas).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductPick(busy: Boolean, spinning: Boolean, onPick: (List<MealEntryInput>) -> Unit) {
    val house by koinInject<HouseStore>().house.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var qty by rememberSaveable { mutableStateOf("") }
    var unitId by rememberSaveable { mutableStateOf<String?>(null) }
    val current = house ?: return
    val product = chosen?.let { current.products[it] }
    Text(stringResource(Res.string.pick_product), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    if (product == null) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.catalog_search)) }, singleLine = true)
        if (query.isNotBlank()) {
            val words = query.trim().lowercase()
            val found = current.products.values.filter { !it.archived && words in it.name.lowercase() }.sortedBy { it.name.lowercase() }.take(6)
            if (found.isEmpty()) Text(stringResource(Res.string.pick_no_products), color = MaterialTheme.colorScheme.onSurfaceVariant)
            found.forEach { option ->
                ListRow(
                    colors = SheetItemColors,
                    modifier = Modifier.clickable {
                        chosen = option.id
                        unitId = option.displayUnitId
                        qty = ""
                    },
                ) { ProductName(option, current) }
            }
        }
        return
    }
    val converter = current.converter(product)
    val units = current.units.values.filter { converter.isConvertible(it.id) }.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
    ListRow(
        trailingContent = { TextButton({ chosen = null }) { Text(stringResource(Res.string.pick_other_product)) } },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) { ProductName(product, current) }
    OutlinedTextField(
        qty,
        { qty = it },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(Res.string.item_quantity)) },
        suffix = units.firstOrNull { it.id == unitId }?.let { { Text(unitLabel(it)) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
    if (units.size > 1) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            units.forEach { unit -> FilterChip(unit.id == unitId, { unitId = unit.id }, label = { Text(unitLabel(unit)) }) }
        }
    }
    val amount = parse(qty)?.takeIf { it > Quantity.ZERO }
    BusyButton(
        { amount?.let { onPick(listOf(MealEntryInput("product", productId = product.id, qty = it.toString(), unitId = unitId))) } },
        spinning,
        stringResource(Res.string.save),
        Modifier.fillMaxWidth(),
        enabled = amount != null && !busy,
    )
}
