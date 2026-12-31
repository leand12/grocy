package io.github.leand12.grocy.client.plan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.data.MealRef
import io.github.leand12.grocy.client.data.weekOf
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_calendar_month
import io.github.leand12.grocy.client.resources.ic_calendar_view_week
import io.github.leand12.grocy.client.resources.ic_check_circle
import io.github.leand12.grocy.client.resources.ic_chevron_left
import io.github.leand12.grocy.client.resources.ic_chevron_right
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_edit_calendar
import io.github.leand12.grocy.client.resources.ic_event_busy
import io.github.leand12.grocy.client.resources.ic_menu_book
import io.github.leand12.grocy.client.resources.ic_undo
import io.github.leand12.grocy.client.resources.meal_change_day
import io.github.leand12.grocy.client.resources.meal_change_day_text
import io.github.leand12.grocy.client.resources.meal_changed_day
import io.github.leand12.grocy.client.resources.meal_from_rotation
import io.github.leand12.grocy.client.resources.meal_nothing
import io.github.leand12.grocy.client.resources.meal_only_today
import io.github.leand12.grocy.client.resources.meal_open_recipe
import io.github.leand12.grocy.client.resources.meal_revert
import io.github.leand12.grocy.client.resources.meal_revert_text
import io.github.leand12.grocy.client.resources.meal_see_rotation
import io.github.leand12.grocy.client.resources.meal_see_rotation_text
import io.github.leand12.grocy.client.resources.meal_skip
import io.github.leand12.grocy.client.resources.meal_skip_text
import io.github.leand12.grocy.client.resources.meal_skipped
import io.github.leand12.grocy.client.resources.meal_skipped_text
import io.github.leand12.grocy.client.resources.pick_text_day
import io.github.leand12.grocy.client.resources.pick_title_day
import io.github.leand12.grocy.client.resources.plan_add_meal
import io.github.leand12.grocy.client.resources.plan_failed
import io.github.leand12.grocy.client.resources.plan_needs_network_text
import io.github.leand12.grocy.client.resources.plan_needs_network_title
import io.github.leand12.grocy.client.resources.plan_next_week
import io.github.leand12.grocy.client.resources.plan_no_rotation
import io.github.leand12.grocy.client.resources.plan_no_slots_text
import io.github.leand12.grocy.client.resources.plan_no_slots_title
import io.github.leand12.grocy.client.resources.plan_previous_week
import io.github.leand12.grocy.client.resources.plan_rotations
import io.github.leand12.grocy.client.resources.plan_this_week
import io.github.leand12.grocy.client.resources.plan_today
import io.github.leand12.grocy.client.resources.plan_week_range
import io.github.leand12.grocy.client.resources.plan_week_rotation
import io.github.leand12.grocy.client.resources.retry
import io.github.leand12.grocy.client.resources.tab_plan
import io.github.leand12.grocy.client.resources.weekdays_short
import io.github.leand12.grocy.client.stock.SheetItemColors
import io.github.leand12.grocy.client.ui.ActionTooltip
import io.github.leand12.grocy.client.ui.BusyIcon
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.FAB_CLEARANCE
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.MenuActions
import io.github.leand12.grocy.client.ui.MoreMenu
import io.github.leand12.grocy.client.ui.PullRefreshBox
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.WhileVisible
import io.github.leand12.grocy.client.ui.dateText
import io.github.leand12.grocy.client.ui.longDateText
import io.github.leand12.grocy.client.ui.rememberCloseWhenDone
import io.github.leand12.grocy.client.ui.shapedClickable
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

// As semanas são páginas: a do meio é a desta semana, e há anos para cada lado.
private const val WEEKS = 1041
private const val THIS_WEEK = WEEKS / 2

/** A letra de uma semana do ciclo: 0 é A. */
internal fun weekLetter(week: Int): String = ('A' + week).toString()

/**
 * O Plano (docs/fluxos.md, percurso 6): a semana, de segunda a domingo, por dia e por refeição.
 * Desliza-se para mudar de semana; tocar numa refeição muda-a só nesse dia, salta-a ou volta à rotação.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(
    menu: MenuActions,
    onRecipe: (String, String?, MealRef?) -> Unit,
    onRotations: () -> Unit,
    onRotation: (RotationRoute) -> Unit,
    fab: @Composable () -> Unit,
    vm: PlanViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalMessages.current.host
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = THIS_WEEK) { WEEKS }
    var selected by remember { mutableStateOf<Pair<LocalDate, DayMeal>?>(null) }
    var picking by remember { mutableStateOf<Pair<LocalDate, DayMeal>?>(null) }
    // Saltar ou voltar à rotação, enquanto grava: a roda fica nessa opção, e o painel fecha quando acaba.
    var sending by remember { mutableStateOf<MealOption?>(null) }
    val closeWhenDone = rememberCloseWhenDone(vm.busy)
    WhileVisible(vm, state.online) { if (state.online) vm.reload() }
    LaunchedEffect(vm) { vm.events.collect { snackbar.showSnackbar(getString(it)) } }
    val mondayOf = { page: Int -> state.thisMonday.plus(DatePeriod(days = 7 * (page - THIS_WEEK))) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(Res.string.tab_plan)) }, actions = { MoreMenu(menu) }) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = fab,
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                !state.online -> EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.plan_needs_network_title), stringResource(Res.string.plan_needs_network_text))
                state.noSlots -> EmptyState(Res.drawable.ic_calendar_month, stringResource(Res.string.plan_no_slots_title), stringResource(Res.string.plan_no_slots_text))
                else -> {
                    val monday = mondayOf(pager.currentPage)
                    WeekHeader(
                        monday = monday,
                        week = (state.weeks[monday] as? WeekState.Loaded)?.week,
                        thisWeek = monday == state.thisMonday,
                        onPrevious = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                        onNext = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                    )
                    PullRefreshBox(vm.pullRefresh, Modifier.weight(1f)) {
                        HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
                            val pageMonday = mondayOf(page)
                            LaunchedEffect(pageMonday) { vm.load(pageMonday) }
                            WeekPage(state.weeks[pageMonday], onRetry = vm::reload, onRotations = onRotations, onMeal = { date, meal -> selected = date to meal })
                        }
                    }
                }
            }
        }
    }

    selected?.let { (date, meal) ->
        val rotation = vm.rotationOn(date)
        MealSheet(
            date = date,
            meal = meal,
            rotationWeek = rotation?.weekOf(date),
            busy = state.busy,
            sending = sending,
            onDismiss = { closeWhenDone { selected = null } },
            onRecipe = { id, servings ->
                selected = null
                onRecipe(id, servings, MealRef(date.toString(), meal.slotId))
            },
            onChange = {
                selected = null
                picking = date to meal
                vm.loadRecipes()
            },
            onSkip = {
                sending = MealOption.Skip
                vm.skip(date, meal.slotId)
                closeWhenDone { selected = null }
            },
            onRevert = {
                sending = MealOption.Revert
                vm.backToRotation(date, meal.slotId)
                closeWhenDone { selected = null }
            },
            onRotation = rotation?.let { r ->
                {
                    selected = null
                    onRotation(RotationRoute(r.id, r.weekOf(date), date.dayOfWeek.isoDayNumber))
                }
            },
        )
    }
    picking?.let { (date, meal) ->
        PickSheet(
            title = stringResource(Res.string.pick_title_day, meal.slot, longDateText(date).replaceFirstChar { it.lowercase() }),
            text = stringResource(Res.string.pick_text_day),
            recipes = state.recipes,
            onPick = {
                vm.changeDay(date, meal.slotId, it)
                closeWhenDone { picking = null }
            },
            onDismiss = { closeWhenDone { picking = null } },
            busy = state.busy,
        )
    }
}

@Composable
private fun WeekHeader(monday: LocalDate, week: PlanWeek?, thisWeek: Boolean, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Res.drawable.ic_chevron_left, Res.string.plan_previous_week, onPrevious)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            val sunday = monday.plus(DatePeriod(days = 6))
            Text(stringResource(Res.string.plan_week_range, dateText(monday.toString()), dateText(sunday.toString())), style = MaterialTheme.typography.titleMedium)
            val rotation = week?.let { w ->
                val name = w.rotation
                val index = w.week
                if (name != null && index != null) stringResource(Res.string.plan_week_rotation, weekLetter(index), name) else stringResource(Res.string.plan_no_rotation)
            }
            val details = listOfNotNull(rotation, if (thisWeek) stringResource(Res.string.plan_this_week) else null)
            Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        IconAction(Res.drawable.ic_chevron_right, Res.string.plan_next_week, onNext)
    }
}

@Composable
private fun WeekPage(state: WeekState?, onRetry: () -> Unit, onRotations: () -> Unit, onMeal: (LocalDate, DayMeal) -> Unit) {
    when (state) {
        null, WeekState.Loading -> Unit
        WeekState.Failed -> EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.plan_failed)) {
            Button(onRetry) { Text(stringResource(Res.string.retry)) }
        }
        is WeekState.Loaded -> BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth >= GRID_WIDTH) {
                WeekGrid(state.week, onRotations, onMeal)
                return@BoxWithConstraints
            }
            ReadableList(Modifier.fillMaxSize(), bottom = FAB_CLEARANCE) {
                items(state.week.days, key = { it.date.toString() }) { day -> DayCard(day, onMeal) }
                item { RotationsButton(onRotations, Modifier.padding(16.dp)) }
            }
        }
    }
}

@Composable
private fun RotationsButton(onRotations: () -> Unit, modifier: Modifier) {
    OutlinedButton(onRotations, modifier) {
        Icon(painterResource(Res.drawable.ic_calendar_view_week), null)
        Text(stringResource(Res.string.plan_rotations), Modifier.padding(start = 8.dp))
    }
}

/** A partir desta largura, a semana é uma grelha: as refeições nas linhas, os dias nas colunas. */
private val GRID_WIDTH = 840.dp

/** A coluna com o nome das refeições, na grelha. */
private val GRID_SLOT_COLUMN = 104.dp

/**
 * A semana em grelha (docs/fluxos.md, percurso 6). Uma refeição vazia é só um "+", que se destaca ao
 * passar o rato: "Nada planeado" catorze vezes era ruído.
 */
@Composable
private fun WeekGrid(week: PlanWeek, onRotations: () -> Unit, onMeal: (LocalDate, DayMeal) -> Unit) {
    // Todos os dias têm as mesmas refeições, pela ordem da casa.
    val slots = week.days.firstOrNull()?.meals.orEmpty().map { it.slotId to it.slot }
    val names = stringArrayResource(Res.array.weekdays_short)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = FAB_CLEARANCE),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.width(GRID_SLOT_COLUMN))
            week.days.forEach { day -> DayHeader(day, names.getOrNull(day.date.dayOfWeek.isoDayNumber - 1).orEmpty(), Modifier.weight(1f)) }
        }
        slots.forEach { (slotId, slot) ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    slot,
                    Modifier.width(GRID_SLOT_COLUMN).align(Alignment.CenterVertically),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                week.days.forEach { day ->
                    val meal = day.meals.firstOrNull { it.slotId == slotId }
                    val cell = Modifier.weight(1f).fillMaxHeight().heightIn(min = 72.dp)
                    if (meal == null) Spacer(cell) else MealCell(day, meal, cell) { onMeal(day.date, meal) }
                }
            }
        }
        RotationsButton(onRotations, Modifier.padding(start = GRID_SLOT_COLUMN + 8.dp, top = 8.dp))
    }
}

/** O dia no topo de uma coluna: "Ter" e "8", hoje em destaque. */
@Composable
private fun DayHeader(day: PlanDay, weekday: String, modifier: Modifier) {
    val (background, content) = if (day.isToday) {
        MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
    } else {
        Color.Transparent to MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(background).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val label = if (day.isToday) "$weekday · ${stringResource(Res.string.plan_today)}" else weekday
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (day.isToday) content else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(day.date.day.toString(), style = MaterialTheme.typography.titleMedium, color = content)
    }
}

private val MealCellShape = RoundedCornerShape(12.dp)

/** Uma refeição num dia da grelha: o que tem, saltada, mudada só nesse dia, ou feita. */
@Composable
private fun MealCell(day: PlanDay, meal: DayMeal, modifier: Modifier, onClick: () -> Unit) {
    val shape = MealCellShape
    if (meal.entries.isEmpty() && !meal.skipped) {
        val hover = remember { MutableInteractionSource() }
        val hovered by hover.collectIsHoveredAsState()
        val label = stringResource(Res.string.plan_add_meal, meal.slot, longDateText(day.date).replaceFirstChar { it.lowercase() })
        ActionTooltip(label, modifier) {
            Box(
                Modifier.fillMaxSize().border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .hoverable(hover).shapedClickable(shape, onClick = onClick).semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(Res.drawable.ic_add), null, tint = if (hovered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
            }
        }
        return
    }
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = shape,
        color = if (meal.skipped) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow,
        border = when {
            meal.skipped -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            day.isToday -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            else -> null
        },
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (meal.skipped) {
                Text(stringResource(Res.string.meal_skipped), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(Res.string.meal_skipped_text), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            meal.entries.forEach { entry ->
                Text(entry.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (meal.source == "override" && !meal.skipped) {
                Text(stringResource(Res.string.meal_only_today), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
            meal.done?.let { done ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(painterResource(Res.drawable.ic_check_circle), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(doneText(done), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun DayCard(day: PlanDay, onMeal: (LocalDate, DayMeal) -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (day.isToday) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(longDateText(day.date), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                if (day.isToday) Tag(stringResource(Res.string.plan_today), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
            }
            day.meals.forEachIndexed { i, meal ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                MealLine(meal) { onMeal(day.date, meal) }
            }
        }
    }
}

/** Uma refeição de um dia: o que está planeado, saltada, ou nada; a alteração só neste dia assinalada. */
@Composable
internal fun MealLine(meal: DayMeal, onClick: () -> Unit) {
    val onlyToday = @Composable { Tag(stringResource(Res.string.meal_only_today), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) }
    SlotRow(meal.slot, Modifier.clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), trailing = onlyToday.takeIf { meal.source == "override" }) {
        when {
            meal.skipped -> {
                Text(stringResource(Res.string.meal_skipped), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(Res.string.meal_skipped_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            meal.entries.isEmpty() -> Text(stringResource(Res.string.meal_nothing), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> MealEntries(meal.entries)
        }
        meal.done?.let { Box(Modifier.padding(top = 4.dp)) { DoneTag(it) } }
    }
}

/** As opções de uma refeição num dia ("Só neste dia" vem primeiro: a rotação muda-se à parte). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MealSheet(
    date: LocalDate,
    meal: DayMeal,
    rotationWeek: Int?,
    busy: Boolean,
    sending: MealOption?,
    onDismiss: () -> Unit,
    onRecipe: (String, String?) -> Unit,
    onChange: () -> Unit,
    onSkip: () -> Unit,
    onRevert: () -> Unit,
    onRotation: (() -> Unit)?,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${meal.slot} · ${longDateText(date)}", style = MaterialTheme.typography.headlineSmall)
            val where = when (meal.source) {
                "override" -> stringResource(Res.string.meal_changed_day)
                "rotation" -> stringResource(Res.string.meal_from_rotation)
                else -> stringResource(Res.string.meal_nothing)
            }
            val what = meal.entries.joinToString(", ") { it.title }
            Text(listOf(what, where).filter { it.isNotEmpty() }.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
            meal.done?.let { Text(doneText(it).replaceFirstChar { c -> c.uppercase() }, color = MaterialTheme.colorScheme.primary) }
            meal.entries.firstOrNull { it.recipeId != null }?.let { recipe ->
                Option(Res.drawable.ic_menu_book, stringResource(Res.string.meal_open_recipe), null, enabled = !busy) { onRecipe(recipe.recipeId!!, recipe.servings) }
            }
            Option(Res.drawable.ic_edit_calendar, stringResource(Res.string.meal_change_day), stringResource(Res.string.meal_change_day_text), enabled = !busy, onClick = onChange)
            if (!meal.skipped) {
                Option(
                    Res.drawable.ic_event_busy, stringResource(Res.string.meal_skip), stringResource(Res.string.meal_skip_text),
                    enabled = !busy, busy = busy && sending == MealOption.Skip, onClick = onSkip,
                )
            }
            if (meal.source == "override") {
                Option(
                    Res.drawable.ic_undo, stringResource(Res.string.meal_revert), stringResource(Res.string.meal_revert_text),
                    enabled = !busy, busy = busy && sending == MealOption.Revert, onClick = onRevert,
                )
            }
            if (onRotation != null && rotationWeek != null) {
                Option(
                    Res.drawable.ic_calendar_view_week,
                    stringResource(Res.string.meal_see_rotation),
                    stringResource(Res.string.meal_see_rotation_text, weekLetter(rotationWeek)),
                    enabled = !busy,
                    onClick = onRotation,
                )
            }
        }
    }
}

/** As opções da refeição que gravam logo, sem outro painel. */
private enum class MealOption { Skip, Revert }

/** Uma opção do painel da refeição; enquanto a dela grava ([busy]), a roda fica no lugar do ícone. */
@Composable
private fun Option(icon: DrawableResource, title: String, text: String?, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    ListRow(
        supportingContent = text?.let { { Text(it) } },
        leadingContent = { if (busy) BusyIcon() else Icon(painterResource(icon), null) },
        colors = SheetItemColors,
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
    ) { Text(title) }
}
