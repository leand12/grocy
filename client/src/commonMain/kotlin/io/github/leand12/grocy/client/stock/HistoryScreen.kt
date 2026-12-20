package io.github.leand12.grocy.client.stock

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.BatchKind
import io.github.leand12.grocy.client.data.BatchSummary
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.storageOf
import io.github.leand12.grocy.client.data.summary
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.history
import io.github.leand12.grocy.client.resources.history_empty_text
import io.github.leand12.grocy.client.resources.history_empty_title
import io.github.leand12.grocy.client.resources.history_failed
import io.github.leand12.grocy.client.resources.history_needs_network
import io.github.leand12.grocy.client.resources.history_note
import io.github.leand12.grocy.client.resources.history_undone
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_delete
import io.github.leand12.grocy.client.resources.ic_history
import io.github.leand12.grocy.client.resources.ic_info
import io.github.leand12.grocy.client.resources.ic_inventory
import io.github.leand12.grocy.client.resources.ic_lock_open
import io.github.leand12.grocy.client.resources.ic_remove
import io.github.leand12.grocy.client.resources.ic_skillet
import io.github.leand12.grocy.client.resources.ic_snowflake
import io.github.leand12.grocy.client.resources.ic_swap_horiz
import io.github.leand12.grocy.client.resources.ic_tune
import io.github.leand12.grocy.client.resources.ic_water_drop
import io.github.leand12.grocy.client.resources.retry
import io.github.leand12.grocy.client.resources.undo
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.whenText
import io.github.leand12.grocy.stock.BatchDto
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** O histórico (docs/stock.md, Desfazer): do mais recente para o mais antigo, com "Desfazer" em cada um. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(onBack: () -> Unit, vm: HistoryViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalMessages.current.host
    StockSnackbars(vm.actions, snackbar, state.recipes)
    LaunchedEffect(vm) { vm.load() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.history)) },
                navigationIcon = { IconAction(Res.drawable.ic_arrow_back, Res.string.back, onBack) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        ReadableList(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> Unit
                state.failed -> item {
                    val text = if (state.online) Res.string.history_failed else Res.string.history_needs_network
                    EmptyState(Res.drawable.ic_cloud_off, stringResource(text)) {
                        Button(vm::retry) { Text(stringResource(Res.string.retry)) }
                    }
                }
                state.batches.isEmpty() -> item {
                    EmptyState(Res.drawable.ic_history, stringResource(Res.string.history_empty_title), stringResource(Res.string.history_empty_text))
                }
                else -> {
                    item { InfoNote(stringResource(Res.string.history_note), Res.drawable.ic_info) }
                    items(state.batches, key = { it.id }) { batch -> BatchLine(batch, state, onUndo = { vm.actions.undo(batch.id) }) }
                }
            }
        }
    }
}

@Composable
private fun BatchLine(batch: BatchDto, state: HistoryUi, onUndo: () -> Unit) {
    val house by koinInject<HouseStore>().house.collectAsStateWithLifecycle()
    val me = koinInject<Account>().userId
    val summary = remember(batch, house) { batch.summary { id -> house?.storageOf(id) ?: Storage.AMBIENT } }
    // describe é uma função suspensa: o texto chega depois do primeiro desenho.
    val text by produceState("", batch, house, state.recipes) { house?.let { value = describe(batch, it, me, state.recipes) } }
    ListRow(
        supportingContent = { Text(whenText(batch.createdAt)) },
        leadingContent = { Icon(painterResource(summary.icon()), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = {
            if (batch.undoneAt != null) {
                Tag(stringResource(Res.string.history_undone), MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                TextButton(onUndo, enabled = state.online && !state.busy) { Text(stringResource(Res.string.undo)) }
            }
        },
    ) { Text(text) }
}

private fun BatchSummary.icon(): DrawableResource = when (kind) {
    BatchKind.Cook -> Res.drawable.ic_skillet
    BatchKind.Purchase -> if (productIds.size > 1) Res.drawable.ic_inventory else Res.drawable.ic_add
    BatchKind.Consume -> Res.drawable.ic_remove
    BatchKind.Spoil -> Res.drawable.ic_delete
    BatchKind.Open -> Res.drawable.ic_lock_open
    BatchKind.Freeze -> Res.drawable.ic_snowflake
    BatchKind.Thaw -> Res.drawable.ic_water_drop
    BatchKind.Transfer -> Res.drawable.ic_swap_horiz
    BatchKind.Adjust -> Res.drawable.ic_tune
}
