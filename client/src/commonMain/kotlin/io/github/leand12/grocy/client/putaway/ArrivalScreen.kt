package io.github.leand12.grocy.client.putaway

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.arrival_associate
import io.github.leand12.grocy.client.resources.arrival_due
import io.github.leand12.grocy.client.resources.arrival_history_note
import io.github.leand12.grocy.client.resources.arrival_lots
import io.github.leand12.grocy.client.resources.arrival_no_due
import io.github.leand12.grocy.client.resources.arrival_no_due_tag
import io.github.leand12.grocy.client.resources.arrival_nothing
import io.github.leand12.grocy.client.resources.arrival_pending
import io.github.leand12.grocy.client.resources.arrival_pending_text
import io.github.leand12.grocy.client.resources.arrival_ready
import io.github.leand12.grocy.client.resources.arrival_set_due
import io.github.leand12.grocy.client.resources.arrival_title
import io.github.leand12.grocy.client.resources.associate_none
import io.github.leand12.grocy.client.resources.associate_scan
import io.github.leand12.grocy.client.resources.associate_search
import io.github.leand12.grocy.client.resources.associate_title
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.choose
import io.github.leand12.grocy.client.resources.clear_date
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_barcode_scanner
import io.github.leand12.grocy.client.resources.ic_hourglass_top
import io.github.leand12.grocy.client.resources.put_away_action
import io.github.leand12.grocy.client.resources.put_away_done
import io.github.leand12.grocy.client.resources.put_away_failed
import io.github.leand12.grocy.client.resources.put_away_list_changed
import io.github.leand12.grocy.client.resources.undo
import io.github.leand12.grocy.client.resources.undo_conflict
import io.github.leand12.grocy.client.resources.undo_done
import io.github.leand12.grocy.client.scan.IdentifySheet
import io.github.leand12.grocy.client.scan.ScanDialog
import io.github.leand12.grocy.client.scan.canScanBarcodes
import io.github.leand12.grocy.client.ui.Detail
import io.github.leand12.grocy.client.ui.Details
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.ProductName
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.dateText
import io.github.leand12.grocy.client.ui.placeIcon
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.stock.LotDto
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** "O que entrou" (docs/fluxos.md, percurso 2): corrige-se a validade e associa-se o texto livre; desfaz-se pelo aviso. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArrivalScreen(onBack: () -> Unit, vm: ArrivalViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalMessages.current.host
    var dating by remember { mutableStateOf<LotDto?>(null) }
    var associating by remember { mutableStateOf<WaitingItem?>(null) }
    // O item que se está a associar lendo a embalagem.
    var scanningFor by remember { mutableStateOf<String?>(null) }
    val identifying by vm.identifying.collectAsStateWithLifecycle()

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
                ArrivalEvent.ListChanged -> snackbar.showSnackbar(getString(Res.string.put_away_list_changed))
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
            if (noDate > 0) item { Note(pluralStringResource(Res.plurals.arrival_no_due, noDate, noDate)) }
            items(state.lots, key = { it.lot.id }) { LotLine(it, onDate = { dating = it.lot }) }
            if (state.waiting.isNotEmpty()) {
                item { Section(stringResource(Res.string.arrival_pending)) }
                if (state.waiting.any { !it.hasProduct }) item { Note(stringResource(Res.string.arrival_pending_text)) }
                items(state.waiting, key = { it.id }) { item ->
                    ListRow(
                        supportingContent = if (item.hasProduct) ({ Text(stringResource(Res.string.arrival_ready)) }) else null,
                        trailingContent = if (item.hasProduct) null else ({
                            TextButton({ associating = item }, enabled = !state.busy) { Text(stringResource(Res.string.arrival_associate)) }
                        }),
                    ) { ProductName(item.name, item.family) }
                }
                val ready = state.waiting.count { it.hasProduct }
                if (ready > 0) {
                    item {
                        Button(vm::applyAgain, Modifier.padding(16.dp), enabled = !state.busy) {
                            Text(pluralStringResource(Res.plurals.put_away_action, ready, ready))
                        }
                    }
                }
            }
            if (state.lots.isNotEmpty()) item { Note(stringResource(Res.string.arrival_history_note)) }
        }
    }

    dating?.let { lot -> DueDateDialog(lot, onDismiss = { dating = null }, onPick = { vm.setDueDate(lot, it) }) }
    associating?.let { item ->
        AssociateSheet(
            item,
            onDismiss = { associating = null },
            onPick = { vm.associate(item.id, it) },
            onScan = {
                associating = null
                scanningFor = item.id
            },
        )
    }
    scanningFor?.let { itemId ->
        ScanDialog(
            onCode = {
                scanningFor = null
                vm.scannedFor(itemId, it)
            },
            onDismiss = { scanningFor = null },
        )
    }
    identifying?.let { (itemId, code) ->
        IdentifySheet(code, onIdentified = { vm.identifiedFor(itemId, it) }, onDismiss = vm::dismissIdentify)
    }
}

@Composable
private fun LotLine(item: ArrivalLot, onDate: () -> Unit) {
    val details = listOfNotNull(item.amount?.let { Detail(it.text()) }, item.location?.let { Detail(it, placeIcon(item.storage)) })
    val due = item.lot.dueDate
    ListRow(
        supportingContent = { Details(details) },
        trailingContent = {
            TextButton(onDate) {
                Icon(painterResource(Res.drawable.ic_hourglass_top), null, Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (due == null) stringResource(Res.string.arrival_no_due_tag) else stringResource(Res.string.arrival_due, dateText(due)))
            }
        },
        colors = if (item.needsDate) {
            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
        } else {
            ListItemDefaults.colors()
        },
        modifier = Modifier.clickable(onClick = onDate),
    ) { ProductName(item.name, item.family) }
}

/** O calendário do Material 3. Trabalha em milissegundos UTC à meia-noite; a API, em datas ISO. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalTime::class)
@Composable
private fun DueDateDialog(lot: LotDto, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    val initial = lot.dueDate?.let { LocalDate.parse(it).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() }
    val picker = rememberDatePickerState(initialSelectedDateMillis = initial)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                val millis = picker.selectedDateMillis
                onPick(millis?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date.toString() })
                onDismiss()
            }) { Text(stringResource(Res.string.choose)) }
        },
        dismissButton = {
            Row {
                if (lot.dueDate != null) {
                    TextButton({
                        onPick(null)
                        onDismiss()
                    }) { Text(stringResource(Res.string.clear_date)) }
                }
                TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
            }
        },
    ) {
        DatePicker(picker, title = { Text(stringResource(Res.string.arrival_set_due), Modifier.padding(start = 24.dp, top = 16.dp)) })
    }
}

/** Escolher o produto de um item em texto livre. Começa pelos produtos com palavras do texto. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssociateSheet(item: WaitingItem, onDismiss: () -> Unit, onPick: (String) -> Unit, onScan: () -> Unit) {
    val house by koinInject<HouseStore>().house.collectAsStateWithLifecycle()
    var query by rememberSaveable(item.id) { mutableStateOf(item.name) }
    val words = query.lowercase().split(' ').filter { it.length > 2 }
    val products = house?.products?.values.orEmpty()
        .filter { !it.archived && (words.isEmpty() || words.any { w -> w in it.name.lowercase() }) }
        .sortedBy { it.name.lowercase() }
        .take(20)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.associate_title, item.name), style = MaterialTheme.typography.headlineSmall)
            if (canScanBarcodes) {
                FilledTonalButton(onScan, Modifier.fillMaxWidth()) {
                    Icon(painterResource(Res.drawable.ic_barcode_scanner), null, Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(Res.string.associate_scan))
                }
            }
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.associate_search)) }, singleLine = true)
            if (products.isEmpty()) Text(stringResource(Res.string.associate_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
            products.forEach { product ->
                ListRow(
                    modifier = Modifier.clickable {
                        onPick(product.id)
                        onDismiss()
                    },
                ) { ProductName(product, house) }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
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
