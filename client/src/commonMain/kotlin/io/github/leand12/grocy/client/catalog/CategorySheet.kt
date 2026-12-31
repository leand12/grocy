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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.catalog.CategoryInput
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.data.CategoryLine
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.RootCount
import io.github.leand12.grocy.client.data.categoryTree
import io.github.leand12.grocy.client.data.treeLines
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.catalog_categories_order
import io.github.leand12.grocy.client.resources.catalog_hide_subcategories
import io.github.leand12.grocy.client.resources.catalog_nothing
import io.github.leand12.grocy.client.resources.catalog_root_empty
import io.github.leand12.grocy.client.resources.catalog_root_products
import io.github.leand12.grocy.client.resources.catalog_root_subcategories
import io.github.leand12.grocy.client.resources.catalog_show_subcategories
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
import io.github.leand12.grocy.client.resources.ic_folder
import io.github.leand12.grocy.client.resources.ic_info
import io.github.leand12.grocy.client.resources.ic_inventory_2
import io.github.leand12.grocy.client.resources.mode_presence
import io.github.leand12.grocy.client.resources.mode_quantity
import io.github.leand12.grocy.client.resources.named_name
import io.github.leand12.grocy.client.resources.named_new_category
import io.github.leand12.grocy.client.resources.new_product_dimension
import io.github.leand12.grocy.client.resources.product_display_unit
import io.github.leand12.grocy.client.resources.product_mode
import io.github.leand12.grocy.client.resources.product_none
import io.github.leand12.grocy.client.resources.profile_field
import io.github.leand12.grocy.client.ui.BusyContent
import io.github.leand12.grocy.client.ui.CategoryField
import io.github.leand12.grocy.client.ui.ExpandSlot
import io.github.leand12.grocy.client.ui.IconThumb
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.SaveButton
import io.github.leand12.grocy.client.ui.categoryBranch
import io.github.leand12.grocy.client.ui.categoryIndent
import io.github.leand12.grocy.client.ui.displayUnitLabel
import io.github.leand12.grocy.client.ui.rememberFormSheetState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * As categorias em árvore (docs/clientes.md, Catálogo). As raízes, que são as secções da Lista e da Despensa, têm o
 * ícone e, por baixo, quantas subcategorias e quantos produtos têm. As de dentro, só com o nome, ficam indentadas e
 * ligadas à de cima pela árvore das famílias dos produtos, debaixo de um ramo que se abre com a seta à direita. Os ramos começam fechados, para a lista se ler de uma vez. Tocar no nome abre o
 * formulário; no modo Reordenar, as setas mudam a ordem entre irmãs, e tocar não abre nada.
 */
@Composable
internal fun CategoryTreeList(
    state: CatalogUi,
    editable: Boolean,
    reordering: Boolean,
    onEdit: (String) -> Unit,
    onToggle: (String) -> Unit,
    onMove: (String, Boolean) -> Unit,
) {
    val lines = state.categoryTree
    val tree = remember(lines) { lines.treeLines() }
    // Numa lista sem subcategorias, não há setas para alinhar.
    val nested = state.categoryBranches.isNotEmpty()
    ReadableList(Modifier.fillMaxSize()) {
        if (lines.isEmpty()) {
            item { InfoNote(stringResource(Res.string.catalog_nothing), Res.drawable.ic_inventory_2) }
        } else {
            item { InfoNote(stringResource(Res.string.catalog_categories_order), Res.drawable.ic_info) }
        }
        itemsIndexed(lines, key = { _, it -> it.id }) { i, line ->
            val count = state.rootCounts[line.id]?.takeIf { line.depth == 0 }
            ListRow(
                leadingContent = count?.let {
                    { IconThumb(Res.drawable.ic_folder, container = MaterialTheme.colorScheme.primaryContainer, content = MaterialTheme.colorScheme.onPrimaryContainer) }
                },
                supportingContent = count?.let { { Text(rootCountText(it)) } },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (reordering) {
                            // As irmãs de uma linha à vista estão todas à vista: o ramo delas está aberto.
                            val siblings = lines.filter { it.parentId == line.parentId }
                            MoveArrows(editable, first = siblings.first() == line, last = siblings.last() == line) { up -> onMove(line.id, up) }
                        }
                        if (nested) {
                            ExpandSlot(
                                line.id in state.openCategories,
                                { onToggle(line.id) }.takeIf { line.id in state.categoryBranches },
                                show = Res.string.catalog_show_subcategories,
                                hide = Res.string.catalog_hide_subcategories,
                            )
                        }
                    }
                },
                modifier = Modifier.categoryBranch(line.depth, tree[i])
                    .then(if (editable && !reordering) Modifier.clickable { onEdit(line.id) } else Modifier)
                    .padding(start = categoryIndent(line.depth)),
            ) { Text(line.name, color = if (count != null) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** "2 subcategorias · 14 produtos", sem o que for zero; sem nada, "Sem produtos". */
@Composable
private fun rootCountText(count: RootCount): String = listOfNotNull(
    count.subcategories.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.catalog_root_subcategories, it, it) },
    count.products.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.catalog_root_products, it, it) },
).joinToString(" · ").ifEmpty { stringResource(Res.string.catalog_root_empty) }

/**
 * O que o formulário de uma categoria tira da casa: a sugestão que herdaria, as que podem ficar por cima e
 * as unidades. Serve ao catálogo e a quem cria uma categoria onde a escolhe (docs/fluxos.md,
 * Criar onde se escolhe).
 */
class CategoryOptions(private val house: House) {
    val units: List<UnitDto> = house.units.values.sortedWith(compareBy({ !it.isSystem }, { it.sortOrder }, { it.name.lowercase() }))

    /** A sugestão de perfil que uma categoria dentro de [parentId] herdaria, e de onde. */
    fun profileHint(parentId: String?): Hint<String?> = Hint(house.tree.suggestedProfileKey(parentId), house.profileSuggestedBy(parentId))

    /** As categorias que podem ficar por cima de [id]: todas menos ela e as que estão dentro dela. */
    fun parents(id: String?): List<CategoryLine> =
        house.categoryTree().filter { line -> id == null || id !in house.tree.categoryChain(line.id) }

    /** A categoria inteira, para gravar; uma nova vai para o fim das irmãs. */
    fun input(form: CategoryForm): CategoryInput {
        val order = form.id?.let { house.categories[it]?.sortOrder } ?: house.categories.values.count { it.parentId == form.parentId }
        return CategoryInput(
            name = form.name.trim(),
            sortOrder = order,
            parentId = form.parentId,
            profileKey = form.profileKey,
            dimension = form.dimension,
            displayUnitId = form.displayUnitId.takeIf { form.dimension != null },
            stockMode = form.stockMode,
        )
    }
}

/**
 * O formulário de uma categoria: o nome, a de cima e as sugestões para um produto novo, com a sugestão de
 * perfil que se herdaria e de onde. Guardar passa a categoria a [onSave] e pede para fechar ([onDismiss]); enquanto o
 * pedido corre ([busy]), a roda fica no botão em que se tocou.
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
    busy: Boolean = false,
) {
    var form by remember(initial.id) { mutableStateOf(initial) }
    // Apagar ou guardar: a roda fica no botão em que se tocou.
    var deleting by remember { mutableStateOf(false) }
    val profileHint = remember(form.parentId) { options.profileHint(form.parentId) }
    val parents = remember(initial.id) { options.parents(initial.id) }
    val units = options.units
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

            Text(stringResource(Res.string.category_suggestions), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(Res.string.category_suggestions_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ProfileField(stringResource(Res.string.profile_field), form.profileKey, profileHint) { form = form.copy(profileKey = it) }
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
                if (onDelete != null) {
                    TextButton({
                        deleting = true
                        onDelete()
                    }, enabled = enabled) { BusyContent(busy && deleting) { Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error) } }
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(sheet.leave) { Text(stringResource(Res.string.cancel)) }
                    SaveButton(
                        {
                            deleting = false
                            onSave(form)
                            onDismiss()
                        },
                        dirty = form != initial,
                        busy = busy && !deleting,
                        enabled = enabled && form.name.isNotBlank(),
                    )
                }
            }
        }
    }
}
