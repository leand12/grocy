package io.github.leand12.grocy.client.stock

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
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_kitchen
import io.github.leand12.grocy.client.resources.ic_search
import io.github.leand12.grocy.client.resources.pantry_all
import io.github.leand12.grocy.client.resources.pantry_also_empty
import io.github.leand12.grocy.client.resources.pantry_empty_text
import io.github.leand12.grocy.client.resources.pantry_empty_title
import io.github.leand12.grocy.client.resources.pantry_nothing
import io.github.leand12.grocy.client.resources.pantry_search
import io.github.leand12.grocy.client.resources.stock_finished
import io.github.leand12.grocy.client.resources.stock_opened
import io.github.leand12.grocy.client.resources.stock_present
import io.github.leand12.grocy.client.resources.tab_pantry
import io.github.leand12.grocy.client.ui.DueTag
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.MenuActions
import io.github.leand12.grocy.client.ui.MoreMenu
import io.github.leand12.grocy.client.ui.ProductThumb
import io.github.leand12.grocy.client.ui.text
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** A Despensa (docs/fluxos.md, percurso 4): tocar num produto abre a ficha. */
@OptIn(ExperimentalMaterial3Api::class)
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
            if (state.rows.isEmpty()) {
                item {
                    Text(
                        stringResource(Res.string.pantry_nothing),
                        Modifier.padding(32.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.rows, key = { it.productId }) { row -> PantryLine(row) { onProduct(row.productId) } }
        }
    }
}

@Composable
private fun PantryLine(row: PantryRow, onClick: () -> Unit) {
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
        trailingContent = row.nextDue?.let { { DueTag(it, row.tone) } },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
