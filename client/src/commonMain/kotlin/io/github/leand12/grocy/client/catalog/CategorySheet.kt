package io.github.leand12.grocy.client.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.data.CategoryLine
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.catalog_nothing
import io.github.leand12.grocy.client.resources.category_delete_note
import io.github.leand12.grocy.client.resources.category_edit
import io.github.leand12.grocy.client.resources.category_parent
import io.github.leand12.grocy.client.resources.category_root
import io.github.leand12.grocy.client.resources.category_suggestions
import io.github.leand12.grocy.client.resources.category_suggestions_help
import io.github.leand12.grocy.client.resources.delete
import io.github.leand12.grocy.client.resources.dimension_count
import io.github.leand12.grocy.client.resources.dimension_mass
import io.github.leand12.grocy.client.resources.dimension_volume
import io.github.leand12.grocy.client.resources.ic_arrow_downward
import io.github.leand12.grocy.client.resources.ic_arrow_upward
import io.github.leand12.grocy.client.resources.mode_presence
import io.github.leand12.grocy.client.resources.mode_quantity
import io.github.leand12.grocy.client.resources.named_down
import io.github.leand12.grocy.client.resources.named_name
import io.github.leand12.grocy.client.resources.named_new_category
import io.github.leand12.grocy.client.resources.named_up
import io.github.leand12.grocy.client.resources.product_display_unit
import io.github.leand12.grocy.client.resources.product_mode
import io.github.leand12.grocy.client.resources.product_none
import io.github.leand12.grocy.client.resources.new_product_dimension
import io.github.leand12.grocy.client.resources.rule_due_kind
import io.github.leand12.grocy.client.resources.rule_location_none
import io.github.leand12.grocy.client.resources.rule_location_stays
import io.github.leand12.grocy.client.resources.rule_open_days
import io.github.leand12.grocy.client.resources.rule_open_location
import io.github.leand12.grocy.client.resources.rule_purchase_days
import io.github.leand12.grocy.client.resources.rule_purchase_location
import io.github.leand12.grocy.client.resources.save
import io.github.leand12.grocy.client.ui.unitLabel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * As categorias em árvore (docs/catalogo.md, Categorias): as de dentro indentadas, e as setas mudam a
 * ordem entre irmãs. O catálogo é sobretudo para a web, onde há largura.
 */
@Composable
internal fun CategoryTreeList(lines: List<CategoryLine>, editable: Boolean, onEdit: (String) -> Unit, onMove: (String, Boolean) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        if (lines.isEmpty()) {
            item { Text(stringResource(Res.string.catalog_nothing), Modifier.padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(lines, key = { it.id }) { line ->
            val siblings = lines.filter { it.parentId == line.parentId }
            val index = siblings.indexOfFirst { it.id == line.id }
            ListItem(
                headlineContent = { Text(line.name) },
                trailingContent = {
                    Row {
                        IconButton({ onMove(line.id, true) }, enabled = editable && index > 0) {
                            Icon(painterResource(Res.drawable.ic_arrow_upward), stringResource(Res.string.named_up))
                        }
                        IconButton({ onMove(line.id, false) }, enabled = editable && index < siblings.lastIndex) {
                            Icon(painterResource(Res.drawable.ic_arrow_downward), stringResource(Res.string.named_down))
                        }
                    }
                },
                modifier = Modifier.clickable(enabled = editable) { onEdit(line.id) }.padding(start = (24 * line.depth).dp),
            )
        }
    }
}

/**
 * O formulário de uma categoria: o nome, a de cima, os valores herdados (com o que se herdaria e de onde)
 * e as sugestões para um produto novo.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CategorySheet(
    initial: CategoryForm,
    vm: CatalogViewModel,
    units: List<UnitDto>,
    locations: List<NamedItemDto>,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    var form by remember(initial.id) { mutableStateOf(initial) }
    val hints = remember(form.parentId) { vm.categoryHints(form.parentId) }
    val parents = remember(initial.id) { vm.categoryParents(initial.id) }
    val places = locations.map { it.id to it.name }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(if (initial.id == null) Res.string.named_new_category else Res.string.category_edit), style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(form.name, { form = form.copy(name = it) }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.named_name)) }, singleLine = true)

            Text(stringResource(Res.string.category_parent), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(form.parentId == null, { form = form.copy(parentId = null) }, label = { Text(stringResource(Res.string.category_root)) })
                parents.forEach { line -> FilterChip(form.parentId == line.id, { form = form.copy(parentId = line.id) }, label = { Text(line.path) }) }
            }

            InheritedChoiceField(
                stringResource(Res.string.rule_purchase_location),
                form.purchaseLocation,
                places,
                stringResource(Res.string.rule_location_none),
                hints.purchaseLocation,
            ) { form = form.copy(purchaseLocation = it) }
            InheritedChoiceField(
                stringResource(Res.string.rule_due_kind),
                form.dueKind,
                dueKindOptions(),
                null,
                Hint(dueKindName(hints.dueKind.value), hints.dueKind.from),
            ) { form = form.copy(dueKind = it) }
            InheritedDaysField(stringResource(Res.string.rule_purchase_days), form.purchaseDays, hints.purchaseDays, form.purchaseDays.invalidDays()) {
                form = form.copy(purchaseDays = it)
            }
            InheritedDaysField(stringResource(Res.string.rule_open_days), form.openDays, hints.openDays, form.openDays.invalidDays()) {
                form = form.copy(openDays = it)
            }
            InheritedChoiceField(
                stringResource(Res.string.rule_open_location),
                form.openLocation,
                places,
                stringResource(Res.string.rule_location_stays),
                hints.openLocation,
            ) { form = form.copy(openLocation = it) }

            // Só se copiam para um produto novo, porque dão significado às quantidades guardadas.
            Text(stringResource(Res.string.category_suggestions), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(Res.string.category_suggestions_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(Res.string.new_product_dimension), style = MaterialTheme.typography.labelLarge)
            val dimensions = listOf(
                null to stringResource(Res.string.product_none),
                "mass" to stringResource(Res.string.dimension_mass),
                "volume" to stringResource(Res.string.dimension_volume),
                "count" to stringResource(Res.string.dimension_count),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dimensions.forEach { (dimension, label) ->
                    FilterChip(form.dimension == dimension, { form = form.copy(dimension = dimension, displayUnitId = null) }, label = { Text(label) })
                }
            }
            form.dimension?.let { dimension ->
                Text(stringResource(Res.string.product_display_unit), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(form.displayUnitId == null, { form = form.copy(displayUnitId = null) }, label = { Text(stringResource(Res.string.product_none)) })
                    units.filter { it.dimension == dimension }.forEach { unit ->
                        FilterChip(form.displayUnitId == unit.id, { form = form.copy(displayUnitId = unit.id) }, label = { Text(unitLabel(unit)) })
                    }
                }
            }
            Text(stringResource(Res.string.product_mode), style = MaterialTheme.typography.labelLarge)
            val modes = listOf(null to stringResource(Res.string.product_none), "quantity" to stringResource(Res.string.mode_quantity), "presence" to stringResource(Res.string.mode_presence))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                modes.forEach { (mode, label) -> FilterChip(form.stockMode == mode, { form = form.copy(stockMode = mode) }, label = { Text(label) }) }
            }

            if (onDelete != null) {
                Text(stringResource(Res.string.category_delete_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) TextButton(onDelete, enabled = enabled) { Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error) }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
                    Button({
                        vm.saveCategory(form)
                        onDismiss()
                    }, enabled = enabled && form.name.isNotBlank() && !form.purchaseDays.invalidDays() && !form.openDays.invalidDays()) {
                        Text(stringResource(Res.string.save))
                    }
                }
            }
        }
    }
}
