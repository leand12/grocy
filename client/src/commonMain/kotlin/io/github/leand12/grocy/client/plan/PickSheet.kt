package io.github.leand12.grocy.client.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.recipes.servingsText
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_remove
import io.github.leand12.grocy.client.resources.pick_clear
import io.github.leand12.grocy.client.resources.pick_no_recipes
import io.github.leand12.grocy.client.resources.pick_note
import io.github.leand12.grocy.client.resources.pick_note_hint
import io.github.leand12.grocy.client.resources.pick_recipes
import io.github.leand12.grocy.client.resources.pick_save_note
import io.github.leand12.grocy.client.resources.recipe_fewer
import io.github.leand12.grocy.client.resources.recipe_more
import io.github.leand12.grocy.client.resources.save
import io.github.leand12.grocy.client.stock.SheetItemColors
import io.github.leand12.grocy.plan.MealEntryInput
import io.github.leand12.grocy.recipes.RecipeSummaryDto
import io.github.leand12.grocy.units.Quantity
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * O que comer numa refeição: uma receita, com as porções (começam nas da receita), ou uma nota. Com
 * [onClear], a refeição pode ficar vazia (numa célula da rotação). [onPick] recebe as entradas novas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickSheet(
    title: String,
    text: String,
    recipes: List<RecipeSummaryDto>,
    onPick: (List<MealEntryInput>) -> Unit,
    onDismiss: () -> Unit,
    onClear: (() -> Unit)? = null,
) {
    var chosen by remember { mutableStateOf<RecipeSummaryDto?>(null) }
    var servings by remember { mutableStateOf(Quantity.ONE) }
    var note by rememberSaveable { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(Res.string.pick_recipes), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            if (recipes.isEmpty()) Text(stringResource(Res.string.pick_no_recipes), color = MaterialTheme.colorScheme.onSurfaceVariant)
            recipes.forEach { recipe ->
                val selected = chosen?.id == recipe.id
                ListItem(
                    headlineContent = { Text(recipe.name) },
                    supportingContent = { Text(servingsText(Quantity.parse(recipe.servings))) },
                    colors = if (selected) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else SheetItemColors,
                    modifier = Modifier.clickable {
                        chosen = recipe
                        servings = Quantity.parse(recipe.servings)
                    },
                )
            }
            chosen?.let { recipe ->
                // Escolhida a receita, acertam-se as porções e guarda-se.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedIconButton({ if (servings > Quantity.ONE) servings -= Quantity.ONE }) {
                        Icon(painterResource(Res.drawable.ic_remove), stringResource(Res.string.recipe_fewer))
                    }
                    Text(servingsText(servings), Modifier.padding(horizontal = 16.dp).weight(1f), style = MaterialTheme.typography.titleMedium)
                    OutlinedIconButton({ servings += Quantity.ONE }) { Icon(painterResource(Res.drawable.ic_add), stringResource(Res.string.recipe_more)) }
                }
                Button({ onPick(listOf(MealEntryInput("recipe", recipeId = recipe.id, servings = servings.toString()))) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.save))
                }
            }
            val saveNote = { if (note.isNotBlank()) onPick(listOf(MealEntryInput("note", note = note.trim()))) }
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
                if (onClear != null) TextButton(onClear) { Text(stringResource(Res.string.pick_clear), color = MaterialTheme.colorScheme.error) }
                FilledTonalButton(saveNote, enabled = note.isNotBlank()) { Text(stringResource(Res.string.pick_save_note)) }
            }
        }
    }
}
