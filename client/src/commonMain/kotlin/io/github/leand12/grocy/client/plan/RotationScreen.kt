package io.github.leand12.grocy.client.plan

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.client.recipes.servingsText
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_edit
import io.github.leand12.grocy.client.resources.ic_info
import io.github.leand12.grocy.client.resources.meal_note
import io.github.leand12.grocy.client.resources.pick_text_cell
import io.github.leand12.grocy.client.resources.pick_title_cell
import io.github.leand12.grocy.client.resources.plan_failed
import io.github.leand12.grocy.client.resources.plan_needs_network_text
import io.github.leand12.grocy.client.resources.plan_needs_network_title
import io.github.leand12.grocy.client.resources.retry
import io.github.leand12.grocy.client.resources.rotation_cell_empty
import io.github.leand12.grocy.client.resources.rotation_edit
import io.github.leand12.grocy.client.resources.rotation_grid_note
import io.github.leand12.grocy.client.resources.rotation_note
import io.github.leand12.grocy.client.resources.rotation_since
import io.github.leand12.grocy.client.resources.rotation_week
import io.github.leand12.grocy.client.resources.rotation_weeks
import io.github.leand12.grocy.client.resources.weekdays
import io.github.leand12.grocy.client.resources.weekdays_short
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.ChipChoices
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.longDateText
import io.github.leand12.grocy.client.ui.rememberCloseWhenDone
import io.github.leand12.grocy.client.ui.shapedClickable
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.units.Quantity
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Uma rotação, um dia de cada vez (docs/fluxos.md, percurso 6): a semana do ciclo, o dia e as
 * refeições desse dia. Mudar uma refeição aqui muda-a em todas as voltas do ciclo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RotationScreen(
    route: RotationRoute,
    onBack: () -> Unit,
    vm: RotationViewModel = koinViewModel(key = route.toString()) { parametersOf(route) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalMessages.current.host
    var editing by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<DayMeal?>(null) }
    // Os painéis ficam abertos, com a roda no botão, até o pedido acabar (docs/fluxos.md, Esperar pela rede).
    val closeWhenDone = rememberCloseWhenDone(vm.busy)
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is RotationEvent.Message -> snackbar.showSnackbar(event.arg?.let { getString(event.message, it) } ?: getString(event.message))
                RotationEvent.Deleted -> onBack()
            }
        }
    }
    val rotation = state.rotation
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(rotation?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconAction(Res.drawable.ic_arrow_back, Res.string.back, onBack) },
                actions = {
                    if (rotation != null && state.online) {
                        IconAction(Res.drawable.ic_edit, Res.string.rotation_edit, { editing = true })
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            // A grelha precisa de espaço para os sete dias lado a lado.
            val grid = maxWidth >= GRID_WIDTH
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when {
                    !state.online -> EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.plan_needs_network_title), stringResource(Res.string.plan_needs_network_text))
                    state.failed -> EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.plan_failed)) {
                        Button(vm::load) { Text(stringResource(Res.string.retry)) }
                    }
                    rotation == null -> Unit
                    else -> {
                        val details = listOf(
                            pluralStringResource(Res.plurals.rotation_weeks, rotation.weekCount, rotation.weekCount),
                            stringResource(Res.string.rotation_since, longDateText(LocalDate.parse(rotation.startsOn)).replaceFirstChar { it.lowercase() }),
                        )
                        Text(
                            details.joinToString(" · "),
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (grid) {
                            InfoNote(stringResource(Res.string.rotation_grid_note), Res.drawable.ic_info)
                            repeat(rotation.weekCount) { week ->
                                WeekGrid(rotation.weekCount, week, state.slots, state.cells) { weekday, meal ->
                                    vm.select(week, weekday)
                                    picking = meal
                                    vm.loadRecipes()
                                }
                            }
                        } else {
                            if (rotation.weekCount > 1) {
                                val weeks = (0 until rotation.weekCount).map { week ->
                                    week to if (rotation.weekCount <= 4) stringResource(Res.string.rotation_week, weekLetter(week)) else weekLetter(week)
                                }
                                ChipChoices(weeks, state.week, Modifier.padding(horizontal = 16.dp)) { vm.select(week = it) }
                            }
                            val short = stringArrayResource(Res.array.weekdays_short)
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                (1..7).forEach { day ->
                                    FilterChip(state.weekday == day, onClick = { vm.select(weekday = day) }, label = { Text(short.getOrNull(day - 1).orEmpty()) })
                                }
                            }
                            Surface(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Column {
                                    state.meals.forEachIndexed { i, meal ->
                                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                                        MealLine(meal) {
                                            picking = meal
                                            vm.loadRecipes()
                                        }
                                    }
                                }
                            }
                            InfoNote(stringResource(Res.string.rotation_note, weekLetter(state.week)), Res.drawable.ic_info)
                        }
                    }
                }
            }
        }
    }

    if (editing && rotation != null) {
        RotationFormSheet(
            rotation,
            state.busy,
            onSave = {
                vm.update(it)
                closeWhenDone { editing = false }
            },
            onDismiss = { closeWhenDone { editing = false } },
            onDelete = {
                vm.delete()
                closeWhenDone { editing = false }
            },
        )
    }
    picking?.let { meal ->
        val day = stringArrayResource(Res.array.weekdays).getOrNull(state.weekday - 1)?.replaceFirstChar { it.lowercase() }.orEmpty()
        PickSheet(
            title = stringResource(Res.string.pick_title_cell, meal.slot, day, weekLetter(state.week)),
            text = stringResource(Res.string.pick_text_cell, weekLetter(state.week)),
            recipes = state.recipes,
            onPick = {
                vm.changeCell(meal.slotId, it)
                closeWhenDone { picking = null }
            },
            onDismiss = { closeWhenDone { picking = null } },
            onClear = {
                vm.changeCell(meal.slotId, emptyList())
                closeWhenDone { picking = null }
            },
            busy = state.busy,
        )
    }
}

/** A largura a partir da qual a rotação se mostra em grelha; a coluna das refeições tem [SLOT_WIDTH]. */
private val GRID_WIDTH = 720.dp
private val SLOT_WIDTH = 88.dp

/**
 * Uma semana do ciclo na grelha (docs/fluxos.md, percurso 6): os dias em colunas e as refeições em
 * linhas. Tocar numa célula muda-a em todas as voltas do ciclo.
 */
@Composable
private fun WeekGrid(weekCount: Int, week: Int, slots: List<NamedItemDto>, cells: Map<CellKey, List<MealEntryLine>>, onCell: (Int, DayMeal) -> Unit) {
    val short = stringArrayResource(Res.array.weekdays_short)
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 8.dp)) {
            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (weekCount > 1) stringResource(Res.string.rotation_week, weekLetter(week)) else "",
                    Modifier.width(SLOT_WIDTH).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                (1..7).forEach { day ->
                    Text(
                        short.getOrNull(day - 1).orEmpty(),
                        Modifier.weight(1f).padding(horizontal = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            slots.forEach { slot ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.height(IntrinsicSize.Min)) {
                    Text(
                        slot.name,
                        Modifier.width(SLOT_WIDTH).padding(start = 8.dp, top = 12.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    (1..7).forEach { day ->
                        val entries = cells[CellKey(week, day, slot.id)].orEmpty()
                        GridCell(entries, Modifier.weight(1f).fillMaxHeight()) { onCell(day, DayMeal(slot.id, slot.name, entries, null)) }
                    }
                }
            }
        }
    }
}

private val GridCellShape = RoundedCornerShape(8.dp)

/** As entradas de uma célula, curtas: o nome e, por baixo, as porções ou a quantidade. */
@Composable
private fun GridCell(entries: List<MealEntryLine>, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.shapedClickable(GridCellShape, onClick = onClick).padding(horizontal = 6.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (entries.isEmpty()) {
            Text(stringResource(Res.string.rotation_cell_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
        entries.forEach { entry ->
            Column {
                Text(entry.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val details = when (entry.kind) {
                    "recipe" -> entry.servings?.let { servingsText(Quantity.parse(it)) }
                    "product" -> entry.amount?.text()
                    else -> stringResource(Res.string.meal_note)
                }
                if (details != null) Text(details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
