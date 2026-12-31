package io.github.leand12.grocy.client.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.catalog.spokenName
import io.github.leand12.grocy.client.data.MealRef
import io.github.leand12.grocy.client.plan.DoneTag
import io.github.leand12.grocy.client.plan.MealEntries
import io.github.leand12.grocy.client.plan.SlotRow
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.action_consume
import io.github.leand12.grocy.client.resources.action_consume_amount
import io.github.leand12.grocy.client.resources.action_finished
import io.github.leand12.grocy.client.resources.action_open_amount
import io.github.leand12.grocy.client.resources.choose_consume_title
import io.github.leand12.grocy.client.resources.consume_amount_field
import io.github.leand12.grocy.client.resources.consume_amount_text
import io.github.leand12.grocy.client.resources.action_on_list
import io.github.leand12.grocy.client.resources.action_open
import io.github.leand12.grocy.client.resources.action_put_on_list
import io.github.leand12.grocy.client.resources.action_spoil
import io.github.leand12.grocy.client.resources.action_spoil_amount
import io.github.leand12.grocy.client.resources.ic_add_shopping_cart
import io.github.leand12.grocy.client.resources.ic_check_circle
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_error
import io.github.leand12.grocy.client.resources.ic_event
import io.github.leand12.grocy.client.resources.ic_hourglass_empty
import io.github.leand12.grocy.client.resources.ic_hourglass_bottom
import io.github.leand12.grocy.client.resources.ic_production_quantity_limits
import io.github.leand12.grocy.client.resources.ic_shopping_cart
import io.github.leand12.grocy.client.resources.ic_today
import io.github.leand12.grocy.client.resources.meal_only_today
import io.github.leand12.grocy.client.resources.meal_skipped
import io.github.leand12.grocy.client.resources.meal_skipped_text
import io.github.leand12.grocy.client.resources.ic_lock_open
import io.github.leand12.grocy.client.resources.stock_check
import io.github.leand12.grocy.client.resources.stock_check_lot
import io.github.leand12.grocy.client.resources.stock_limit_passed
import io.github.leand12.grocy.client.resources.stock_opened
import io.github.leand12.grocy.client.resources.stock_present
import io.github.leand12.grocy.client.resources.stock_recheck_yes
import io.github.leand12.grocy.client.resources.tab_today
import io.github.leand12.grocy.client.resources.today_all_good
import io.github.leand12.grocy.client.resources.today_attention
import io.github.leand12.grocy.client.resources.today_attention_count
import io.github.leand12.grocy.client.resources.today_dates_good
import io.github.leand12.grocy.client.resources.today_due_soon
import io.github.leand12.grocy.client.resources.today_empty_text
import io.github.leand12.grocy.client.resources.today_empty_title
import io.github.leand12.grocy.client.resources.today_lots_count
import io.github.leand12.grocy.client.resources.today_low
import io.github.leand12.grocy.client.resources.today_meals
import io.github.leand12.grocy.client.resources.today_meals_failed
import io.github.leand12.grocy.client.resources.today_meals_none
import io.github.leand12.grocy.client.resources.today_meals_offline
import io.github.leand12.grocy.client.resources.today_missing
import io.github.leand12.grocy.client.resources.today_no_spoil
import io.github.leand12.grocy.client.resources.today_no_spoil_amount
import io.github.leand12.grocy.client.resources.today_none_keep
import io.github.leand12.grocy.client.resources.today_none_minimum
import io.github.leand12.grocy.client.resources.today_offline
import io.github.leand12.grocy.client.resources.today_still_good
import io.github.leand12.grocy.client.resources.today_yes_consume
import io.github.leand12.grocy.client.resources.today_yes_consume_ask
import io.github.leand12.grocy.client.stock.AmountSheet
import io.github.leand12.grocy.client.stock.OpenSheet
import io.github.leand12.grocy.client.stock.PutOnListSheet
import io.github.leand12.grocy.client.stock.StockDueTag
import io.github.leand12.grocy.client.stock.StockSnackbars
import io.github.leand12.grocy.client.ui.BusyContent
import io.github.leand12.grocy.client.ui.Detail
import io.github.leand12.grocy.client.ui.Details
import io.github.leand12.grocy.client.ui.DueTone
import io.github.leand12.grocy.client.stock.attentionText
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.FAB_CLEARANCE
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.MenuActions
import io.github.leand12.grocy.client.ui.MoreMenu
import io.github.leand12.grocy.client.ui.ProductName
import io.github.leand12.grocy.client.ui.ProductThumb
import io.github.leand12.grocy.client.ui.PullRefreshBox
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.SectionHeader
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.WhileVisible
import io.github.leand12.grocy.client.ui.longDateText
import io.github.leand12.grocy.client.ui.placeIcon
import io.github.leand12.grocy.client.ui.placeName
import io.github.leand12.grocy.client.ui.rememberCloseWhenDone
import io.github.leand12.grocy.client.ui.rowAnimation
import io.github.leand12.grocy.client.ui.shapedClickable
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.client.ui.theme.extraColors
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** O "Hoje" (docs/fluxos.md, percurso 4), o ecrã inicial: o que pede atenção e as refeições de hoje. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    menu: MenuActions,
    onProduct: (String) -> Unit,
    onLot: (productId: String, lotId: String) -> Unit,
    onRecipe: (String, String?, MealRef?) -> Unit,
    fab: @Composable () -> Unit,
    vm: TodayViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val running by vm.actions.running.collectAsStateWithLifecycle()
    // As folhas de abrir e de gastar quanto ficam abertas, com a roda no botão, até a operação acabar.
    val closeWhenDone = rememberCloseWhenDone(vm.actions.busy)
    val snackbar = LocalMessages.current.host
    var listing by remember { mutableStateOf<MissingAlert?>(null) }
    // O lote sem código fechado de que se está a dizer quanto se gastou.
    var consuming by remember { mutableStateOf<LotAlert?>(null) }
    val consume = { alert: LotAlert -> if (alert.asksAmount) consuming = alert else vm.consume(alert) }
    // O lote que se está a abrir, com o painel "Abri" e "Gastei"; por presença, abre-se logo.
    var opening by remember { mutableStateOf<LotAlert?>(null) }
    val open = { alert: LotAlert -> if (alert.presence) vm.open(alert) else opening = alert }
    StockSnackbars(vm.actions, snackbar)
    WhileVisible(vm) { vm.watchMeals() }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(Res.string.tab_today)) }, actions = { MoreMenu(menu) }) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = fab,
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        if (!state.loaded) return@Scaffold
        val actionsOn = state.online && !state.busy
        PullRefreshBox(vm.pullRefresh, Modifier.fillMaxSize().padding(padding)) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                val split = maxWidth >= 900.dp && !state.empty
                val alerts: LazyListScope.() -> Unit = {
                    if (state.empty) {
                        item { EmptyState(Res.drawable.ic_today, stringResource(Res.string.today_empty_title), stringResource(Res.string.today_empty_text)) }
                    } else {
                        attention(state, split, actionsOn, running, vm, onProduct, { onLot(it.productId, it.lotId) }, consume, open)
                    }
                }
                val meals: LazyListScope.() -> Unit = {
                    item { SectionHeader(stringResource(Res.string.today_meals), state.today?.let { longDateText(it) }) }
                    item { Meals(state.meals, onRecipe) }
                }
                if (split) {
                    Row(Modifier.widthIn(max = 1240.dp).fillMaxSize()) {
                        ReadableList(Modifier.weight(0.58f), bottom = FAB_CLEARANCE, content = alerts)
                        ReadableList(Modifier.weight(0.42f), bottom = FAB_CLEARANCE) {
                            meals()
                            missing(state.missing, onProduct) { listing = it }
                        }
                    }
                } else {
                    ReadableList(Modifier.fillMaxSize(), bottom = FAB_CLEARANCE) {
                        alerts()
                        if (!state.empty) missing(state.missing, onProduct) { listing = it }
                        meals()
                    }
                }
            }
        }
    }

    listing?.let { alert ->
        PutOnListSheet(spokenName(alert.name, alert.family), state.lists, onDismiss = { listing = null }) {
            vm.putOnList(alert.productId, it)
            listing = null
        }
    }
    opening?.let { alert ->
        OpenSheet(
            spokenName(alert.name, alert.family), alert.opens, alert.openUnit, alert.openingPreview,
            onOpen = { opened, used, hours -> vm.openWith(alert, opened, used, hours) },
            onDismiss = { closeWhenDone { opening = null } },
            busy = state.busy,
        )
    }
    consuming?.let { alert ->
        AmountSheet(
            stringResource(Res.string.choose_consume_title, spokenName(alert.name, alert.family)),
            text = stringResource(Res.string.consume_amount_text),
            label = stringResource(Res.string.consume_amount_field),
            action = stringResource(Res.string.action_consume),
            unit = alert.askUnit,
            initial = alert.askInitial,
            onDone = { vm.consumeAmount(alert, it) },
            onDismiss = { closeWhenDone { consuming = null } },
            busy = state.busy,
        )
    }
}

/** "Gastar 1 L"; num lote sem código fechado, só "Gastar", porque pergunta quanto; por presença, "Acabou". */
@Composable
private fun consumeLabel(alert: LotAlert): String = when {
    alert.presence -> stringResource(Res.string.action_finished)
    else -> alert.quick?.let { stringResource(Res.string.action_consume_amount, it.text()) } ?: stringResource(Res.string.action_consume)
}

private fun LazyListScope.attention(
    state: TodayUi,
    split: Boolean,
    actionsOn: Boolean,
    running: Any?,
    vm: TodayViewModel,
    onProduct: (String) -> Unit,
    onLot: (LotAlert) -> Unit,
    onConsume: (LotAlert) -> Unit,
    onOpen: (LotAlert) -> Unit,
) {
    val count = state.expired.size + state.dueSoon.size + state.checks.size + if (split) 0 else state.missing.size
    item {
        val label = if (split) Res.plurals.today_lots_count else Res.plurals.today_attention_count
        SectionHeader(stringResource(Res.string.today_attention), if (count > 0) pluralStringResource(label, count, count) else null)
    }
    if (count == 0) item {
        InfoNote(stringResource(if (state.missing.isEmpty()) Res.string.today_all_good else Res.string.today_dates_good), Res.drawable.ic_check_circle)
    }
    if (!state.online && (state.expired.isNotEmpty() || state.dueSoon.isNotEmpty() || state.checks.isNotEmpty())) {
        item { InfoNote(stringResource(Res.string.today_offline), Res.drawable.ic_cloud_off) }
    }
    if (state.expired.isNotEmpty()) {
        item { GroupTitle(Res.drawable.ic_hourglass_empty, stringResource(Res.string.stock_limit_passed), MaterialTheme.colorScheme.error) }
        alertGroup(state.expired, { it.lotId }) { AttentionRow(it, state.today, actionsOn, running, vm, onProduct, onLot, onConsume, onOpen, expired = true) }
    }
    if (state.checks.isNotEmpty()) {
        item { GroupTitle(Res.drawable.ic_error, stringResource(Res.string.stock_check), MaterialTheme.extraColors.onWarnContainer) }
        alertGroup(state.checks, { it.lotId }) { AttentionRow(it, state.today, actionsOn, running, vm, onProduct, onLot, onConsume, onOpen, check = true) }
    }
    if (state.dueSoon.isNotEmpty()) {
        item {
            val title = pluralStringResource(Res.plurals.today_due_soon, state.dueSoonDays, state.dueSoonDays)
            GroupTitle(Res.drawable.ic_hourglass_bottom, title, MaterialTheme.extraColors.onWarnContainer)
        }
        alertGroup(state.dueSoon, { it.lotId }) { AttentionRow(it, state.today, actionsOn, running, vm, onProduct, onLot, onConsume, onOpen) }
    }
}

private fun LazyListScope.missing(rows: List<MissingAlert>, onProduct: (String) -> Unit, onList: (MissingAlert) -> Unit) {
    if (rows.isEmpty()) return
    item { GroupTitle(Res.drawable.ic_production_quantity_limits, stringResource(Res.string.today_missing), MaterialTheme.colorScheme.onSurfaceVariant) }
    alertGroup(rows, { "missing-" + it.productId }) { MissingRow(it, onProduct, onList) }
}

/** Um cartão por grupo, com uma chave por alerta para animar apenas as linhas que mudaram. */
private fun <T> LazyListScope.alertGroup(rows: List<T>, key: (T) -> String, row: @Composable (T) -> Unit) {
    itemsIndexed(rows, key = { _, value -> key(value) }) { index, value ->
        val top = if (index == 0) 16.dp else 0.dp
        val bottom = if (index == rows.lastIndex) 16.dp else 0.dp
        Surface(
            rowAnimation().padding(horizontal = 16.dp).padding(bottom = if (index == rows.lastIndex) 12.dp else 0.dp),
            shape = RoundedCornerShape(top, top, bottom, bottom),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column {
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                row(value)
            }
        }
    }
}

@Composable
private fun GroupTitle(icon: DrawableResource, title: String, tint: Color) {
    // Um título, para um leitor de ecrã saltar de grupo em grupo.
    Row(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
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

/**
 * A miniatura, o nome, o que é e o tipo de validade, que abrem a ficha, e por baixo as ações. As ações
 * ocupam a largura toda do cartão, e não só a coluna do texto, para caberem numa linha no telemóvel.
 *
 * A parte de cima é um só alvo: a miniatura e o nome, cada um com o seu clique, eram duas paragens do Tab para
 * o mesmo, e o anel do foco, desenhado por dentro, tapava a primeira letra do nome. As margens passam para
 * dentro do alvo, para o anel ter espaço sem mudar onde fica o texto.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlertRow(
    productId: String,
    name: String,
    family: String?,
    details: List<Detail>,
    kind: String?,
    onProduct: () -> Unit,
    due: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(
            Modifier.fillMaxWidth().shapedClickable(AlertTargetShape, onClick = onProduct).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ProductThumb(productId, name)
            Column(Modifier.weight(1f)) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    ProductName(name, family, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleMedium)
                    due?.invoke()
                }
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) { Details(details) }
                if (kind != null) Text(kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) { actions() }
    }
}

private val AlertTargetShape = RoundedCornerShape(12.dp)

/** O espaço dentro dos botões de um alerta: o do Material (24 dp) não deixava caber três num telemóvel. */
private val AlertButtonPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)

@Composable
private fun spoilLabel(alert: LotAlert, answer: Boolean = false): String {
    val amount = alert.amount?.text()
    return when {
        answer && amount != null -> stringResource(Res.string.today_no_spoil_amount, amount)
        answer -> stringResource(Res.string.today_no_spoil)
        amount != null -> stringResource(Res.string.action_spoil_amount, amount)
        else -> stringResource(Res.string.action_spoil)
    }
}

@Composable
private fun lotDetails(alert: LotAlert): List<Detail> = listOfNotNull(
    Detail(alert.amount?.text() ?: stringResource(Res.string.stock_present)),
    Detail(stringResource(Res.string.stock_opened), Res.drawable.ic_lock_open).takeIf { alert.opened },
    // O congelado não se escreve: é o sítio que o diz, com o ícone dele (docs/fluxos.md, Os detalhes de uma linha).
    Detail(placeName(alert.storage), placeIcon(alert.storage)),
)

/**
 * Um lote que pede atenção (docs/fluxos.md, percurso 4), com a validade numa etiqueta, como na Despensa. Depois de um
 * limite, "Deitar fora" vem em destaque, mas gastar continua possível: quem tem o lote na mão é que decide. Num lote por
 * verificar, a app pergunta se ainda está bom, e as duas respostas têm o mesmo peso: o "Sim" dispensa o lembrete ou
 * confirma as condições ([LotAlert.recheck]) e, depois de uma data de preferência, gasta. O que só se resolve no lote
 * (registar o rótulo, mudar de sítio, acabar de descongelar) leva ao painel dele.
 */
@Composable
private fun AttentionRow(
    alert: LotAlert,
    today: LocalDate?,
    on: Boolean,
    running: Any?,
    vm: TodayViewModel,
    onProduct: (String) -> Unit,
    onLot: (LotAlert) -> Unit,
    onConsume: (LotAlert) -> Unit,
    onOpen: (LotAlert) -> Unit,
    expired: Boolean = false,
    check: Boolean = false,
) {
    val kind = attentionText(alert.dueDate, alert.preservation, expired)
    val issue = alert.preservation?.issue
    // Em "Verificar", um lote com uma condição por confirmar não tem data: o título do grupo já diz o que é.
    val due: (@Composable () -> Unit)? = if (check && issue != null) null else ({
        StockDueTag(alert.dueDate, alert.preservation, if (expired) DueTone.Past else DueTone.Soon, today)
    })
    val passed = today != null && alert.dueDate?.let { LocalDate.parse(it) < today } == true
    AlertRow(alert.productId, alert.name, alert.family, lotDetails(alert), kind, onProduct = { onProduct(alert.productId) }, due = due) {
        val consume = consumeLabel(alert)
        // A roda fica no botão em que se tocou, enquanto a operação dele corre.
        val busy = { action: AlertAction -> running == AlertTap(alert.lotId, action) }
        when {
            expired -> {
                Button({ vm.spoil(alert) }, enabled = on, contentPadding = AlertButtonPadding) { BusyContent(busy(AlertAction.Spoil)) { Text(spoilLabel(alert)) } }
                TextButton({ onConsume(alert) }, enabled = on) { BusyContent(busy(AlertAction.Consume)) { Text(consume) } }
            }
            check && (alert.recheck != null || (issue == null && passed)) -> {
                Text(stringResource(Res.string.today_still_good), Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge)
                if (alert.recheck != null) {
                    Button({ vm.recheck(alert) }, enabled = on, contentPadding = AlertButtonPadding) {
                        BusyContent(busy(AlertAction.Recheck)) { Text(stringResource(Res.string.stock_recheck_yes)) }
                    }
                } else {
                    val yes = if (alert.presence) consume else alert.quick?.let { stringResource(Res.string.today_yes_consume, it.text()) } ?: stringResource(Res.string.today_yes_consume_ask)
                    Button({ onConsume(alert) }, enabled = on, contentPadding = AlertButtonPadding) { BusyContent(busy(AlertAction.Consume)) { Text(yes) } }
                }
                FilledTonalButton({ vm.spoil(alert) }, enabled = on, contentPadding = AlertButtonPadding) {
                    BusyContent(busy(AlertAction.Spoil)) { Text(spoilLabel(alert, answer = true)) }
                }
            }
            check && issue != null -> {
                // Ver o lote não precisa de rede: as ações do painel é que ficam desligadas.
                FilledTonalButton({ onLot(alert) }, contentPadding = AlertButtonPadding) { Text(stringResource(Res.string.stock_check_lot)) }
                TextButton({ vm.spoil(alert) }, enabled = on) { BusyContent(busy(AlertAction.Spoil)) { Text(spoilLabel(alert)) } }
            }
            else -> {
                FilledTonalButton({ onConsume(alert) }, enabled = on, contentPadding = AlertButtonPadding) { BusyContent(busy(AlertAction.Consume)) { Text(consume) } }
                if (alert.canOpen) OutlinedButton({ onOpen(alert) }, enabled = on, contentPadding = AlertButtonPadding) {
                    BusyContent(busy(AlertAction.Open)) {
                        Text(alert.opens?.let { stringResource(Res.string.action_open_amount, it.text()) } ?: stringResource(Res.string.action_open))
                    }
                }
                TextButton({ vm.spoil(alert) }, enabled = on) { BusyContent(busy(AlertAction.Spoil)) { Text(spoilLabel(alert)) } }
            }
        }
    }
}

@Composable
private fun MissingRow(alert: MissingAlert, onProduct: (String) -> Unit, onList: (MissingAlert) -> Unit) {
    val details = when {
        alert.presence -> stringResource(Res.string.today_none_keep)
        alert.has != null && alert.minimum != null -> stringResource(Res.string.today_low, alert.has.text(), alert.minimum.text())
        else -> stringResource(Res.string.today_none_minimum, alert.minimum?.text().orEmpty())
    }
    AlertRow(alert.productId, alert.name, alert.family, listOf(Detail(details)), null, onProduct = { onProduct(alert.productId) }) {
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
private fun Meals(meals: MealsUi, onRecipe: (String, String?, MealRef?) -> Unit) {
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

/** Tocar numa receita abre-a com as porções e a refeição (docs/fluxos.md, percurso 5); a feita diz quem a fez. */
@Composable
private fun MealRow(meal: MealLine, onRecipe: (String, String?, MealRef?) -> Unit) {
    SlotRow(meal.slot, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        if (meal.entries.isEmpty()) {
            Text(stringResource(Res.string.meal_skipped), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(Res.string.meal_skipped_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MealEntries(meal.entries, onRecipe = { id, servings -> onRecipe(id, servings, meal.meal) })
        // As marcas vão por baixo, e não à direita: a seta de abrir a receita fica na ponta da linha.
        if (meal.onlyToday || meal.done != null) {
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (meal.onlyToday) Tag(stringResource(Res.string.meal_only_today), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                meal.done?.let { DoneTag(it) }
            }
        }
    }
}
