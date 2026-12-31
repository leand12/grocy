package io.github.leand12.grocy.client.putaway

import io.github.leand12.grocy.client.data.printedDate
import io.github.leand12.grocy.client.stock.LabelDialog
import io.github.leand12.grocy.client.stock.stockDateText
import io.github.leand12.grocy.client.resources.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.arrival_history_note
import io.github.leand12.grocy.client.resources.arrival_lots
import io.github.leand12.grocy.client.resources.arrival_nothing
import io.github.leand12.grocy.client.resources.arrival_title
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_hourglass_top
import io.github.leand12.grocy.client.resources.put_away_done
import io.github.leand12.grocy.client.resources.put_away_failed
import io.github.leand12.grocy.client.resources.undo
import io.github.leand12.grocy.client.resources.undo_conflict
import io.github.leand12.grocy.client.resources.undo_done
import io.github.leand12.grocy.client.ui.BusyContent
import io.github.leand12.grocy.client.ui.Detail
import io.github.leand12.grocy.client.ui.Details
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.ProductName
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.placeIcon
import io.github.leand12.grocy.client.ui.placeName
import io.github.leand12.grocy.client.ui.rememberTapped
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.stock.LotDto
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** "O que entrou" (docs/fluxos.md, percurso 2): corrige-se a validade dos lotes; desfaz-se pelo aviso. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArrivalScreen(onBack: () -> Unit, vm: ArrivalViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalMessages.current.host
    var dating by remember { mutableStateOf<LotDto?>(null) }
    // O lote cuja data se está a gravar: a roda fica no botão da linha dele.
    var saving by rememberTapped<String>(state.busy)

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is ArrivalEvent.Applied -> {
                    val result = snackbar.showSnackbar(
                        getPluralString(Res.plurals.put_away_done, event.count, event.count),
                        actionLabel = getString(Res.string.undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) vm.undo(event.batchId)
                }
                ArrivalEvent.Undone -> snackbar.showSnackbar(getString(Res.string.undo_done))
                ArrivalEvent.Empty -> onBack()
                ArrivalEvent.UndoConflict -> snackbar.showSnackbar(getString(Res.string.undo_conflict))
                ArrivalEvent.Failed -> snackbar.showSnackbar(getString(Res.string.put_away_failed))
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.arrival_title)) },
                navigationIcon = { IconAction(Res.drawable.ic_arrow_back, Res.string.back, onBack) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        ReadableList(Modifier.fillMaxSize().padding(padding)) {
            item {
                val text = if (state.lots.isEmpty()) {
                    stringResource(Res.string.arrival_nothing)
                } else {
                    pluralStringResource(Res.plurals.arrival_lots, state.lots.size, state.lots.size)
                }
                Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val noDate = state.lots.count { it.needsDate }
            if (noDate > 0) item { Note(pluralStringResource(Res.plurals.stock_arrival_dates, noDate, noDate)) }
            items(state.lots, key = { it.lot.id }) { LotLine(it, saving = state.busy && saving == it.lot.id, enabled = !state.busy, onDate = { dating = it.lot }) }
            if (state.lots.isNotEmpty()) item { Note(stringResource(Res.string.arrival_history_note)) }
        }
    }

    dating?.let { lot ->
        LabelDialog(lot.printedDate(), onDismiss = { dating = null }, onPick = {
            saving = lot.id
            vm.setDueDate(lot, it)
        })
    }
}

@Composable
private fun LotLine(item: ArrivalLot, saving: Boolean, enabled: Boolean, onDate: () -> Unit) {
    val details = listOfNotNull(item.amount?.let { Detail(it.text()) }, Detail(placeName(item.storage), placeIcon(item.storage)))
    val due = stockDateText(item.lot.dueDate, item.lot.preservation)
    ListRow(
        supportingContent = { Details(details + listOfNotNull(due?.let { Detail(it) })) },
        trailingContent = {
            TextButton(onDate, enabled = enabled) {
                BusyContent(saving) {
                    Icon(painterResource(Res.drawable.ic_hourglass_top), null, Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(if (item.lot.printedDate() == null) Res.string.stock_label_add else Res.string.stock_label_change))
                }
            }
        },
        colors = if (item.needsDate) {
            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
        } else {
            ListItemDefaults.colors()
        },
        modifier = Modifier.clickable(enabled = enabled, onClick = onDate),
    ) { ProductName(item.name, item.family) }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(12.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
