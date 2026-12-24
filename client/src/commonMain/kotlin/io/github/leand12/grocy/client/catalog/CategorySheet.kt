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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.catalog.CategoryInput
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.data.CategoryLine
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.categoryTree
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
import io.github.leand12.grocy.client.resources.new_product_dimension
import io.github.leand12.grocy.client.resources.product_display_unit
import io.github.leand12.grocy.client.resources.product_mode
import io.github.leand12.grocy.client.resources.product_none
import io.github.leand12.grocy.client.resources.profile_legacy_category
import io.github.leand12.grocy.client.resources.profile_no_suggestion
import io.github.leand12.grocy.client.resources.profile_no_suggestion_help
import io.github.leand12.grocy.client.resources.profile_field
import io.github.leand12.grocy.client.resources.rule_due_kind
import io.github.leand12.grocy.client.ui.CategoryField
import io.github.leand12.grocy.client.ui.Expander
import io.github.leand12.grocy.client.ui.FAB_CLEARANCE
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.SaveButton
import io.github.leand12.grocy.client.ui.displayUnitLabel
import io.github.leand12.grocy.client.ui.rememberFormSheetState
import org.jetbrains.compose.resources.stringResource

/**
 * As categorias em árvore (docs/catalogo.md, Categorias): as de dentro indentadas, e as setas mudam a
 * ordem entre irmãs. O catálogo é sobretudo para a web, onde há largura.
 */
@Composable
internal fun CategoryTreeList(lines: List<CategoryLine>, editable: Boolean, onEdit: (String) -> Unit, onMove: (String, Boolean) -> Unit) {
    ReadableList(Modifier.fillMaxSize(), bottom = FAB_CLEARANCE) {
        if (lines.isEmpty()) {
            item { Text(stringResource(Res.string.catalog_nothing), Modifier.padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(lines, key = { it.id }) { line ->
            val siblings = lines.filter { it.parentId == line.parentId }
            val index = siblings.indexOfFirst { it.id == line.id }
            ListRow(
                trailingContent = {
                    Row {
                        IconAction(Res.drawable.ic_arrow_upward, Res.string.named_up, { onMove(line.id, true) }, enabled = editable && index > 0)
                        IconAction(Res.drawable.ic_arrow_downward, Res.string.named_down, { onMove(line.id, false) }, enabled = editable && index < siblings.lastIndex)
                    }
                },
                modifier = Modifier.clickable(enabled = editable) { onEdit(line.id) }.padding(start = (24 * line.depth).dp),
            ) { Text(line.name) }
        }
    }
}

/**
 * O que o formulário de uma categoria tira da casa: o que herdaria, as que podem ficar por cima, as
 * unidades e as localizações. Serve ao catálogo e a quem cria uma categoria onde a escolhe (docs/fluxos.md,
 * Criar onde se escolhe).
 */
class CategoryOptions(private val house: House) {
    val units: List<UnitDto> = house.units.values.sortedWith(compareBy({ !it.isSystem }, { it.sortOrder }, { it.name.lowercase() }))
    val locations: List<NamedItemDto> = house.locations.values.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))

    /** O que uma categoria dentro de [parentId] herdaria. */
    fun hints(parentId: String?): CategoryHints {
        return CategoryHints(
            dueKind = house.hint(house.tree.inheritedDueKind(null, parentId)),
            rules = house.ruleHints(null, parentId),
            profile = Hint(house.tree.suggestedProfileKey(parentId), house.profileSuggestedBy(parentId)),
        )
    }

    /** As categorias que podem ficar por cima de [id]: todas menos ela e as que estão dentro dela. */
    fun parents(id: String?): List<CategoryLine> =
        house.categoryTree().filter { line -> id == null || id !in house.tree.categoryChain(line.id) }

    /** A categoria inteira, para gravar; uma nova vai para o fim das irmãs. Null se um número de dias não servir. */
    fun input(form: CategoryForm): CategoryInput? {
        val dueRules = form.rules.dueInputs() ?: return null
        val order = form.id?.let { house.categories[it]?.sortOrder } ?: house.categories.values.count { it.parentId == form.parentId }
        return CategoryInput(
            name = form.name.trim(),
            sortOrder = order,
            parentId = form.parentId,
            profileKey = form.profileKey,
            updatePreservation = true,
            dueKind = (form.dueKind as? Own.Value)?.value,
            dimension = form.dimension,
            displayUnitId = form.displayUnitId.takeIf { form.dimension != null },
            stockMode = form.stockMode,
            dueRules = dueRules,
            locationRules = form.rules.locationInputs(),
        )
    }
}

/**
 * O formulário de uma categoria: o nome, a de cima, os valores herdados (com o que se herdaria e de onde)
 * e as sugestões para um produto novo. Guardar fecha o painel e passa a categoria a [onSave].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CategorySheet(
    initial: CategoryForm,
    options: CategoryOptions,
    enabled: Boolean,
    onSave: (CategoryForm) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var form by remember(initial.id) { mutableStateOf(initial) }
    val hints = remember(form.parentId) { options.hints(form.parentId) }
    val parents = remember(initial.id) { options.parents(initial.id) }
    val units = options.units
    val places = options.locations.map { it.id to it.name }
    val sheet = rememberFormSheetState(dirty = form != initial, onDismiss)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet.sheet) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(if (initial.id == null) Res.string.named_new_category else Res.string.category_edit), style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(form.name, { form = form.copy(name = it) }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.named_name)) }, singleLine = true)

            CategoryField(
                stringResource(Res.string.category_parent),
                parents,
                form.parentId,
                stringResource(Res.string.category_root),
                onSelect = { form = form.copy(parentId = it) },
                modifier = Modifier.fillMaxWidth(),
            )

            if (initial.rules != OwnRules() || initial.dueKind != Own.Inherit) {
                Expander(stringResource(Res.string.profile_legacy_category), forceOpen = form.rules.invalid) {
                    InheritedChoiceField(
                        stringResource(Res.string.rule_due_kind),
                        form.dueKind,
                        dueKindOptions(),
                        null,
                        Hint(dueKindName(hints.dueKind.value), hints.dueKind.from),
                    ) { form = form.copy(dueKind = it) }
                    RuleFields(form.rules, hints.rules, places, onChange = { form = form.copy(rules = it) })
                }
            }

            Text(stringResource(Res.string.category_suggestions), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(Res.string.category_suggestions_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ProfileField(
                stringResource(Res.string.profile_field),
                form.profileKey,
                hints.profile,
                noneName = Res.string.profile_no_suggestion,
                noneHelp = Res.string.profile_no_suggestion_help,
            ) { form = form.copy(profileKey = it) }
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
                        FilterChip(form.displayUnitId == unit.id, { form = form.copy(displayUnitId = unit.id) }, label = { Text(displayUnitLabel(unit)) })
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
                    TextButton(sheet.leave) { Text(stringResource(Res.string.cancel)) }
                    SaveButton(
                        {
                            onSave(form)
                            onDismiss()
                        },
                        dirty = form != initial,
                        busy = false,
                        enabled = enabled && form.name.isNotBlank() && !form.rules.invalid,
                    )
                }
            }
        }
    }
}
