package io.github.leand12.grocy.client.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.action_consume_amount
import io.github.leand12.grocy.client.resources.action_finished
import io.github.leand12.grocy.client.resources.action_on_list
import io.github.leand12.grocy.client.resources.action_open
import io.github.leand12.grocy.client.resources.action_put_on_list
import io.github.leand12.grocy.client.resources.action_spoil
import io.github.leand12.grocy.client.resources.action_spoil_amount
import io.github.leand12.grocy.client.resources.ic_add_shopping_cart
import io.github.leand12.grocy.client.resources.ic_check_circle
import io.github.leand12.grocy.client.resources.ic_chevron_right
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_event
import io.github.leand12.grocy.client.resources.ic_event_busy
import io.github.leand12.grocy.client.resources.ic_hourglass_bottom
import io.github.leand12.grocy.client.resources.ic_production_quantity_limits
import io.github.leand12.grocy.client.resources.ic_shopping_cart
import io.github.leand12.grocy.client.resources.ic_today
import io.github.leand12.grocy.client.resources.meal_note
import io.github.leand12.grocy.client.resources.meal_only_today
import io.github.leand12.grocy.client.resources.meal_servings
import io.github.leand12.grocy.client.resources.meal_skipped
import io.github.leand12.grocy.client.resources.meal_skipped_text
import io.github.leand12.grocy.client.resources.stock_opened
import io.github.leand12.grocy.client.resources.stock_present
import io.github.leand12.grocy.client.resources.tab_today
import io.github.leand12.grocy.client.resources.today_all_good
import io.github.leand12.grocy.client.resources.today_attention
import io.github.leand12.grocy.client.resources.today_attention_count
import io.github.leand12.grocy.client.resources.today_best_before
import io.github.leand12.grocy.client.resources.today_due_soon
import io.github.leand12.grocy.client.resources.today_empty_text
import io.github.leand12.grocy.client.resources.today_empty_title
import io.github.leand12.grocy.client.resources.today_expired
import io.github.leand12.grocy.client.resources.today_low
import io.github.leand12.grocy.client.resources.today_meals
import io.github.leand12.grocy.client.resources.today_meals_failed
import io.github.leand12.grocy.client.resources.today_meals_none
import io.github.leand12.grocy.client.resources.today_meals_offline
import io.github.leand12.grocy.client.resources.today_missing
import io.github.leand12.grocy.client.resources.today_no_spoil
import io.github.leand12.grocy.client.resources.today_none_keep
import io.github.leand12.grocy.client.resources.today_none_minimum
import io.github.leand12.grocy.client.resources.today_offline
import io.github.leand12.grocy.client.resources.today_still_good
import io.github.leand12.grocy.client.resources.today_use_by
import io.github.leand12.grocy.client.resources.today_yes_consume
import io.github.leand12.grocy.client.resources.weekdays
import io.github.leand12.grocy.client.recipes.servingsText
import io.github.leand12.grocy.client.stock.PutOnListSheet
import io.github.leand12.grocy.client.stock.StockSnackbars
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.MenuActions
import io.github.leand12.grocy.client.ui.MoreMenu
import io.github.leand12.grocy.client.ui.SectionHeader
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.dateText
import io.github.leand12.grocy.client.ui.display
import io.github.leand12.grocy.client.ui.dueText
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.client.ui.theme.extraColors
import io.github.leand12.grocy.units.Quantity
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** O "Hoje" (docs/fluxos.md, percurso 4), o ecrã inicial: o que pede atenção e as refeições de hoje. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    menu: MenuActions,
    onProduct: (String) -> Unit,
    onRecipe: (String, String?) -> Unit,
    fab: @Composable () -> Unit,
    vm: TodayViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var listing by remember { mutableStateOf<MissingAlert?>(null) }
    StockSnackbars(vm.actions, snackbar)
    LaunchedEffect(Unit) { vm.refresh() }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(Res.string.tab_today)) }, actions = { MoreMenu(menu) }) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = fab,
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        if (!state.loaded) return@Scaffold
        val actionsOn = state.online && !state.busy
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            if (state.empty) {
                item { EmptyState(Res.drawable.ic_today, stringResource(Res.string.today_empty_title), stringResource(Res.string.today_empty_text)) }
            } else {
                attention(state, actionsOn, vm, onProduct, onList = { listing = it })
            }
            item { SectionHeader(stringResource(Res.string.today_meals), state.today?.let { longDate(it) }) }
            item { Meals(state.meals, onRecipe) }
        }
    }

    listing?.let { alert ->
        PutOnListSheet(alert.name, state.lists, onDismiss = { listing = null }) {
            vm.putOnList(alert.productId, it)
            listing = null
        }
    }
}

private fun LazyListScope.attention(state: TodayUi, actionsOn: Boolean, vm: TodayViewModel, onProduct: (String) -> Unit, onList: (MissingAlert) -> Unit) {
    val count = state.expired.size + state.dueSoon.size + state.missing.size
    item {
        SectionHeader(stringResource(Res.string.today_attention), if (count > 0) pluralStringResource(Res.plurals.today_attention_count, count, count) else null)
    }
    if (count == 0) item { InfoNote(stringResource(Res.string.today_all_good), Res.drawable.ic_check_circle) }
    if (!state.online && (state.expired.isNotEmpty() || state.dueSoon.isNotEmpty())) {
        item { InfoNote(stringResource(Res.string.today_offline), Res.drawable.ic_cloud_off) }
    }
    if (state.expired.isNotEmpty()) {
        item { GroupTitle(Res.drawable.ic_event_busy, stringResource(Res.string.today_expired), MaterialTheme.colorScheme.error) }
        item { Group(state.expired) { ExpiredRow(it, state, actionsOn, vm, onProduct) } }
    }
    if (state.dueSoon.isNotEmpty()) {
        item {
            val title = pluralStringResource(Res.plurals.today_due_soon, state.dueSoonDays, state.dueSoonDays)
            GroupTitle(Res.drawable.ic_hourglass_bottom, title, MaterialTheme.extraColors.onWarnContainer)
        }
        item { Group(state.dueSoon) { SoonRow(it, state, actionsOn, vm, onProduct) } }
    }
    if (state.missing.isNotEmpty()) {
        item { GroupTitle(Res.drawable.ic_production_quantity_limits, stringResource(Res.string.today_missing), MaterialTheme.colorScheme.onSurfaceVariant) }
        item { Group(state.missing) { MissingRow(it, onProduct, onList) } }
    }
}

@Composable
private fun GroupTitle(icon: DrawableResource, title: String, tint: Color) {
    Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = tint)
        Spacer(Modifier.size(8.dp))
        Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Um cartão com as linhas de um grupo, separadas por uma linha fina. */
@Composable
private fun <T> Group(rows: List<T>, row: @Composable (T) -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column {
            rows.forEachIndexed { i, value ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                row(value)
            }
        }
    }
}

/** O nome (que abre a ficha), o que é, o tipo de validade e as ações. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlertRow(name: String, details: String, kind: String?, onProduct: () -> Unit, actions: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(name, Modifier.clickable(onClick = onProduct), style = MaterialTheme.typography.titleMedium)
        Text(details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (kind != null) Text(kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) { actions() }
    }
}

@Composable
private fun lotDetails(alert: LotAlert, today: LocalDate?): String {
    val amount = alert.amount?.text() ?: stringResource(Res.string.stock_present)
    val opened = if (alert.opened) " ${stringResource(Res.string.stock_opened)}" else ""
    return listOfNotNull(amount + opened, alert.location, today?.let { dueText(alert.dueDate, it) }).joinToString(" · ")
}

/**
 * Passou a data (docs/fluxos.md, Os dois tipos de validade): depois da data limite, "Deitar fora" vem
 * em destaque; depois do "consumir de preferência", a app pergunta se ainda está bom.
 */
@Composable
private fun ExpiredRow(alert: LotAlert, state: TodayUi, on: Boolean, vm: TodayViewModel, onProduct: (String) -> Unit) {
    val kind = stringResource(if (alert.useBy) Res.string.today_use_by else Res.string.today_best_before)
    AlertRow(alert.name, lotDetails(alert, state.today), kind, onProduct = { onProduct(alert.productId) }) {
        val consume = if (alert.presence) stringResource(Res.string.action_finished) else alert.quick?.let { stringResource(Res.string.action_consume_amount, it.text()) }.orEmpty()
        if (alert.useBy) {
            val spoil = alert.amount?.let { stringResource(Res.string.action_spoil_amount, it.text()) } ?: stringResource(Res.string.action_spoil)
            Button({ vm.spoil(alert) }, enabled = on) { Text(spoil) }
            TextButton({ vm.consume(alert) }, enabled = on) { Text(consume) }
        } else {
            Text(stringResource(Res.string.today_still_good), Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge)
            val yes = if (alert.presence) consume else alert.quick?.let { stringResource(Res.string.today_yes_consume, it.text()) }.orEmpty()
            FilledTonalButton({ vm.consume(alert) }, enabled = on) { Text(yes) }
            FilledTonalButton({ vm.spoil(alert) }, enabled = on) { Text(stringResource(Res.string.today_no_spoil)) }
        }
    }
}

@Composable
private fun SoonRow(alert: LotAlert, state: TodayUi, on: Boolean, vm: TodayViewModel, onProduct: (String) -> Unit) {
    val kind = if (alert.useBy) stringResource(Res.string.today_use_by) else null
    AlertRow(alert.name, lotDetails(alert, state.today), kind, onProduct = { onProduct(alert.productId) }) {
        val consume = if (alert.presence) stringResource(Res.string.action_finished) else alert.quick?.let { stringResource(Res.string.action_consume_amount, it.text()) }.orEmpty()
        FilledTonalButton({ vm.consume(alert) }, enabled = on) { Text(consume) }
        if (!alert.opened) OutlinedButton({ vm.open(alert) }, enabled = on) { Text(stringResource(Res.string.action_open)) }
        TextButton({ vm.spoil(alert) }, enabled = on) { Text(stringResource(Res.string.action_spoil)) }
    }
}

@Composable
private fun MissingRow(alert: MissingAlert, onProduct: (String) -> Unit, onList: (MissingAlert) -> Unit) {
    val details = when {
        alert.presence -> stringResource(Res.string.today_none_keep)
        alert.has != null && alert.minimum != null -> stringResource(Res.string.today_low, alert.has.text(), alert.minimum.text())
        else -> stringResource(Res.string.today_none_minimum, alert.minimum?.text().orEmpty())
    }
    AlertRow(alert.name, details, null, onProduct = { onProduct(alert.productId) }) {
        if (alert.onList != null) {
            Tag(
                stringResource(Res.string.action_on_list, alert.onList),
                MaterialTheme.colorScheme.surfaceContainerHighest,
                MaterialTheme.colorScheme.onSurfaceVariant,
                Res.drawable.ic_shopping_cart,
            )
        } else {
            // Pôr na lista funciona sem rede, como o resto da lista.
            FilledTonalButton({ onList(alert) }) {
                Icon(painterResource(Res.drawable.ic_add_shopping_cart), null, Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(Res.string.action_put_on_list))
            }
        }
    }
}

@Composable
private fun Meals(meals: MealsUi, onRecipe: (String, String?) -> Unit) {
    when (meals) {
        MealsUi.Loading -> Unit
        MealsUi.Offline -> InfoNote(stringResource(Res.string.today_meals_offline), Res.drawable.ic_cloud_off)
        MealsUi.Failed -> InfoNote(stringResource(Res.string.today_meals_failed), Res.drawable.ic_cloud_off)
        is MealsUi.Loaded -> if (meals.meals.isEmpty()) {
            InfoNote(stringResource(Res.string.today_meals_none), Res.drawable.ic_event)
        } else {
            Group(meals.meals) { MealRow(it, onRecipe) }
        }
    }
}

/** Tocar numa receita abre-a com as porções da refeição (docs/fluxos.md, percurso 5). */
@Composable
private fun MealRow(meal: MealLine, onRecipe: (String, String?) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(meal.slot, Modifier.width(96.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            if (meal.entries.isEmpty()) {
                Text(stringResource(Res.string.meal_skipped), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(Res.string.meal_skipped_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            meal.entries.forEach { entry ->
                val recipeId = entry.recipeId
                Row(
                    if (recipeId != null) Modifier.fillMaxWidth().clickable { onRecipe(recipeId, entry.servings) } else Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.bodyLarge)
                        val details = when (entry.kind) {
                            "recipe" -> entry.servings?.let { servingsText(Quantity.parse(it)) }
                            "product" -> entry.amount?.text()
                            else -> stringResource(Res.string.meal_note)
                        }
                        if (details != null) Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (recipeId != null) Icon(painterResource(Res.drawable.ic_chevron_right), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (meal.onlyToday) {
            Tag(stringResource(Res.string.meal_only_today), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        }
    }
}

/** "Segunda, 30 nov". */
@Composable
private fun longDate(date: LocalDate): String {
    val days = stringArrayResource(Res.array.weekdays)
    val day = days.getOrNull(date.dayOfWeek.isoDayNumber - 1)
    val short = dateText(date.toString())
    return if (day != null) "$day, $short" else short
}
