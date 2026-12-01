package io.github.leand12.grocy.client.plan

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_edit
import io.github.leand12.grocy.client.resources.ic_info
import io.github.leand12.grocy.client.resources.pick_text_cell
import io.github.leand12.grocy.client.resources.pick_title_cell
import io.github.leand12.grocy.client.resources.plan_failed
import io.github.leand12.grocy.client.resources.plan_needs_network_text
import io.github.leand12.grocy.client.resources.plan_needs_network_title
import io.github.leand12.grocy.client.resources.retry
import io.github.leand12.grocy.client.resources.rotation_edit
import io.github.leand12.grocy.client.resources.rotation_note
import io.github.leand12.grocy.client.resources.rotation_since
import io.github.leand12.grocy.client.resources.rotation_week
import io.github.leand12.grocy.client.resources.rotation_weeks
import io.github.leand12.grocy.client.resources.weekdays
import io.github.leand12.grocy.client.resources.weekdays_short
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.longDateText
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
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
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<DayMeal?>(null) }
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is RotationEvent.Message -> snackbar.showSnackbar(event.week?.let { getString(event.message, it) } ?: getString(event.message))
                RotationEvent.Deleted -> onBack()
            }
        }
    }
    val rotation = state.rotation
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(rotation?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onBack) { Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.back)) } },
                actions = {
                    if (rotation != null && state.online) {
                        IconButton({ editing = true }) { Icon(painterResource(Res.drawable.ic_edit), stringResource(Res.string.rotation_edit)) }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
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
                    if (rotation.weekCount > 1) {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            repeat(rotation.weekCount) { week ->
                                SegmentedButton(
                                    selected = state.week == week,
                                    onClick = { vm.select(week = week) },
                                    shape = SegmentedButtonDefaults.itemShape(week, rotation.weekCount),
                                ) { Text(if (rotation.weekCount <= 4) stringResource(Res.string.rotation_week, weekLetter(week)) else weekLetter(week)) }
                            }
                        }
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

    if (editing && rotation != null) {
        RotationFormSheet(
            rotation,
            state.busy,
            onSave = {
                editing = false
                vm.update(it)
            },
            onDismiss = { editing = false },
            onDelete = {
                editing = false
                vm.delete()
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
                picking = null
                vm.changeCell(meal.slotId, it)
            },
            onDismiss = { picking = null },
            onClear = {
                picking = null
                vm.changeCell(meal.slotId, emptyList())
            },
        )
    }
}
