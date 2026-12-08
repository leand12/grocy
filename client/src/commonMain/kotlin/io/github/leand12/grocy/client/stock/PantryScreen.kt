package io.github.leand12.grocy.client.stock

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_expand_less
import io.github.leand12.grocy.client.resources.ic_expand_more
import io.github.leand12.grocy.client.resources.ic_kitchen
import io.github.leand12.grocy.client.resources.ic_search
import io.github.leand12.grocy.client.resources.list_no_category
import io.github.leand12.grocy.client.resources.pantry_all
import io.github.leand12.grocy.client.resources.pantry_all_categories
import io.github.leand12.grocy.client.resources.pantry_also_empty
import io.github.leand12.grocy.client.resources.pantry_empty_text
import io.github.leand12.grocy.client.resources.pantry_empty_title
import io.github.leand12.grocy.client.resources.pantry_hide_varieties
import io.github.leand12.grocy.client.resources.pantry_nothing
import io.github.leand12.grocy.client.resources.pantry_search
import io.github.leand12.grocy.client.resources.pantry_show_varieties
import io.github.leand12.grocy.client.resources.stock_finished
import io.github.leand12.grocy.client.resources.stock_opened
import io.github.leand12.grocy.client.resources.stock_present
import io.github.leand12.grocy.client.resources.tab_pantry
import io.github.leand12.grocy.client.ui.DueTag
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.MenuActions
import io.github.leand12.grocy.client.ui.MoreMenu
import io.github.leand12.grocy.client.ui.ProductThumb
import io.github.leand12.grocy.client.ui.SectionHeader
import io.github.leand12.grocy.client.ui.text
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** A Despensa (docs/fluxos.md, percurso 4): tocar num produto abre a ficha. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PantryScreen(menu: MenuActions, onProduct: (String) -> Unit, fab: @Composable () -> Unit, vm: PantryViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(Res.string.tab_pantry)) }, actions = { MoreMenu(menu) }) },
        floatingActionButton = fab,
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        if (!state.loaded) return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            if (state.empty) {
                item { EmptyState(Res.drawable.ic_kitchen, stringResource(Res.string.pantry_empty_title), stringResource(Res.string.pantry_empty_text)) }
                return@LazyColumn
            }
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = vm::setQuery,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text(stringResource(Res.string.pantry_search)) },
                    leadingIcon = { Icon(painterResource(Res.drawable.ic_search), null) },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                )
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(state.location == null, onClick = { vm.setLocation(null) }, label = { Text(stringResource(Res.string.pantry_all)) })
                    state.locations.forEach { location ->
                        FilterChip(state.location == location.id, onClick = { vm.setLocation(location.id) }, label = { Text(location.name) })
                    }
                    FilterChip(state.alsoEmpty, onClick = vm::toggleAlsoEmpty, label = { Text(stringResource(Res.string.pantry_also_empty)) })
                }
            }
            // A categoria de qualquer nível: "Tubérculos" mostra tudo o que está por baixo.
            if (state.categories.isNotEmpty()) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(state.category == null, onClick = { vm.setCategory(null) }, label = { Text(stringResource(Res.string.pantry_all_categories)) })
                        state.categories.forEach { category ->
                            FilterChip(state.category == category.id, onClick = { vm.setCategory(category.id) }, label = { Text(category.name) })
                        }
                    }
                }
            }
            if (state.sections.isEmpty()) {
                item {
                    Text(
                        stringResource(Res.string.pantry_nothing),
                        Modifier.padding(32.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            for (section in state.sections) {
                stickyHeader(key = "s-" + section.title) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        SectionHeader(section.title ?: stringResource(Res.string.list_no_category))
                    }
                }
                for (row in section.rows) {
                    item(key = row.productId) {
                        PantryLine(row, onExpand = { vm.toggleExpanded(row.productId) }.takeIf { row.varieties.isNotEmpty() }) { onProduct(row.productId) }
                    }
                    if (row.expanded) {
                        items(row.varieties, key = { it.productId }) { variety ->
                            PantryLine(variety, onExpand = null, indent = true) { onProduct(variety.productId) }
                        }
                    }
                }
            }
        }
    }
}

/** Uma linha da Despensa. Um pai tem [onExpand], que abre as variedades; uma variedade fica [indent]ada. */
@Composable
private fun PantryLine(row: PantryRow, onExpand: (() -> Unit)?, indent: Boolean = false, onClick: () -> Unit) {
    val amount = when {
        !row.inStock -> stringResource(Res.string.stock_finished)
        row.amount == null -> stringResource(Res.string.stock_present)
        else -> row.amount.text()
    }
    val details = buildList {
        add(amount)
        if (row.opened) add(stringResource(Res.string.stock_opened))
        if (row.locations.isNotEmpty()) add(row.locations.joinToString(", "))
    }
    ListItem(
        headlineContent = { Text(row.name) },
        leadingContent = { ProductThumb(row.productId, row.name) },
        supportingContent = { Text(details.joinToString(" · ")) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                row.nextDue?.let { DueTag(it, row.tone) }
                if (onExpand != null) {
                    IconButton(onExpand) {
                        Icon(
                            painterResource(if (row.expanded) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more),
                            stringResource(if (row.expanded) Res.string.pantry_hide_varieties else Res.string.pantry_show_varieties),
                        )
                    }
                }
            }
        },
        modifier = Modifier.clickable(onClick = onClick).then(if (indent) Modifier.padding(start = 24.dp) else Modifier),
    )
}
