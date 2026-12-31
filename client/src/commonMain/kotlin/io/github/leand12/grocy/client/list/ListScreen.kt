package io.github.leand12.grocy.client.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.catalog.spokenName
import io.github.leand12.grocy.client.data.shoppingThrough
import io.github.leand12.grocy.client.recipes.ProductPickerSheet
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.already_in_cart
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.choose
import io.github.leand12.grocy.client.resources.close
import io.github.leand12.grocy.client.resources.delete
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_auto_awesome
import io.github.leand12.grocy.client.resources.ic_close
import io.github.leand12.grocy.client.resources.ic_cloud_done
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_edit_note
import io.github.leand12.grocy.client.resources.ic_event_upcoming
import io.github.leand12.grocy.client.resources.ic_expand_less
import io.github.leand12.grocy.client.resources.ic_expand_more
import io.github.leand12.grocy.client.resources.ic_inventory
import io.github.leand12.grocy.client.resources.ic_shopping_cart
import io.github.leand12.grocy.client.resources.ic_swap_horiz
import io.github.leand12.grocy.client.resources.ic_sync
import io.github.leand12.grocy.client.resources.item_auto_note
import io.github.leand12.grocy.client.resources.item_auto_presence
import io.github.leand12.grocy.client.resources.item_auto_why
import io.github.leand12.grocy.client.resources.item_free_text_note
import io.github.leand12.grocy.client.resources.item_move_to
import io.github.leand12.grocy.client.resources.item_not_here
import io.github.leand12.grocy.client.resources.item_note
import io.github.leand12.grocy.client.resources.item_note_hint
import io.github.leand12.grocy.client.resources.item_quantity
import io.github.leand12.grocy.client.resources.item_quantity_help
import io.github.leand12.grocy.client.resources.item_quantity_invalid
import io.github.leand12.grocy.client.resources.list_add_hint
import io.github.leand12.grocy.client.resources.list_add_text
import io.github.leand12.grocy.client.resources.list_add_text_help
import io.github.leand12.grocy.client.resources.list_all_in_cart
import io.github.leand12.grocy.client.resources.list_already_on
import io.github.leand12.grocy.client.resources.list_associate
import io.github.leand12.grocy.client.resources.list_auto
import io.github.leand12.grocy.client.resources.list_auto_short
import io.github.leand12.grocy.client.resources.list_cart
import io.github.leand12.grocy.client.resources.list_carted_by
import io.github.leand12.grocy.client.resources.list_carted_by_you
import io.github.leand12.grocy.client.resources.list_create_default
import io.github.leand12.grocy.client.resources.list_empty_text
import io.github.leand12.grocy.client.resources.list_empty_title
import io.github.leand12.grocy.client.resources.list_free_text
import io.github.leand12.grocy.client.resources.list_no_category
import io.github.leand12.grocy.client.resources.list_none_text
import io.github.leand12.grocy.client.resources.list_none_title
import io.github.leand12.grocy.client.resources.list_offline
import io.github.leand12.grocy.client.resources.list_offline_banner
import io.github.leand12.grocy.client.resources.list_one_pack
import io.github.leand12.grocy.client.resources.list_pending
import io.github.leand12.grocy.client.resources.list_save_failed
import io.github.leand12.grocy.client.resources.list_synced_at
import io.github.leand12.grocy.client.resources.list_syncing
import io.github.leand12.grocy.client.resources.list_tick
import io.github.leand12.grocy.client.resources.list_untick
import io.github.leand12.grocy.client.resources.nothing
import io.github.leand12.grocy.client.resources.prepare_list_default
import io.github.leand12.grocy.client.resources.price_field
import io.github.leand12.grocy.client.resources.price_last
import io.github.leand12.grocy.client.resources.price_last_no_date
import io.github.leand12.grocy.client.resources.price_moved
import io.github.leand12.grocy.client.resources.price_new_item
import io.github.leand12.grocy.client.resources.price_none
import io.github.leand12.grocy.client.resources.price_variety
import io.github.leand12.grocy.client.resources.put_away_action
import io.github.leand12.grocy.client.resources.put_away_failed
import io.github.leand12.grocy.client.resources.put_away_list_changed
import io.github.leand12.grocy.client.resources.put_away_needs_network
import io.github.leand12.grocy.client.resources.put_away_text_body
import io.github.leand12.grocy.client.resources.put_away_text_title
import io.github.leand12.grocy.client.resources.refresh_action
import io.github.leand12.grocy.client.resources.refresh_created
import io.github.leand12.grocy.client.resources.refresh_deleted
import io.github.leand12.grocy.client.resources.refresh_done
import io.github.leand12.grocy.client.resources.refresh_failed
import io.github.leand12.grocy.client.resources.refresh_go
import io.github.leand12.grocy.client.resources.refresh_one_week
import io.github.leand12.grocy.client.resources.refresh_other
import io.github.leand12.grocy.client.resources.refresh_text
import io.github.leand12.grocy.client.resources.refresh_two_weeks
import io.github.leand12.grocy.client.resources.refresh_until
import io.github.leand12.grocy.client.resources.refresh_updated
import io.github.leand12.grocy.client.resources.refresh_where
import io.github.leand12.grocy.client.resources.save
import io.github.leand12.grocy.client.resources.tab_list
import io.github.leand12.grocy.client.resources.tag_new
import io.github.leand12.grocy.client.resources.tag_updated
import io.github.leand12.grocy.client.resources.tick
import io.github.leand12.grocy.client.resources.tick_without_price
import io.github.leand12.grocy.client.resources.unknown_add
import io.github.leand12.grocy.client.resources.unknown_field
import io.github.leand12.grocy.client.resources.unknown_hint
import io.github.leand12.grocy.client.resources.unknown_text
import io.github.leand12.grocy.client.resources.unknown_title
import io.github.leand12.grocy.client.scan.IdentifySheet
import io.github.leand12.grocy.client.scan.NewProductSheet
import io.github.leand12.grocy.client.scan.ScanDialog
import io.github.leand12.grocy.client.scan.ScanFab
import io.github.leand12.grocy.client.scan.canScanBarcodes
import io.github.leand12.grocy.client.ui.BusyButton
import io.github.leand12.grocy.client.ui.BusyContent
import io.github.leand12.grocy.client.ui.BusyIcon
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.FAB_CLEARANCE
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.IconThumb
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.MenuActions
import io.github.leand12.grocy.client.ui.MoreMenu
import io.github.leand12.grocy.client.ui.PriceBasis
import io.github.leand12.grocy.client.ui.PriceField
import io.github.leand12.grocy.client.ui.ProductName
import io.github.leand12.grocy.client.ui.ProductThumb
import io.github.leand12.grocy.client.ui.PullRefreshBox
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.WhileVisible
import io.github.leand12.grocy.client.ui.dateText
import io.github.leand12.grocy.client.ui.display
import io.github.leand12.grocy.client.ui.longDateText
import io.github.leand12.grocy.client.ui.moneyText
import io.github.leand12.grocy.client.ui.rememberCloseWhenDone
import io.github.leand12.grocy.client.ui.rowAnimation
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.client.ui.timeText
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.client.ui.unitLabel
import io.github.leand12.grocy.client.ui.unitPriceText
import io.github.leand12.grocy.units.Quantity
import kotlinx.coroutines.delay
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** A Lista (docs/fluxos.md, percurso 1): uma lista de cada vez, por categoria, com o carrinho em baixo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(menu: MenuActions, onArrived: () -> Unit, vm: ListViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalMessages.current.host
    var editing by remember { mutableStateOf<ItemRow?>(null) }
    var associating by remember { mutableStateOf<ItemRow?>(null) }
    var creating by remember { mutableStateOf<Pair<ItemRow, String>?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var askingUntil by remember { mutableStateOf(false) }
    // A folha "Até quando?" e o aviso do texto livre ficam abertos, com a roda no botão, até o pedido acabar.
    val closeRefresh = rememberCloseWhenDone(vm.refreshing)
    val closePutAway = rememberCloseWhenDone(vm.putting)
    // O texto livre riscado que "Arrumar" vai tirar da lista sem o pôr no stock, enquanto o aviso está aberto.
    var warning by remember { mutableStateOf<List<TickedText>?>(null) }
    val scan by vm.scan.collectAsStateWithLifecycle()

    // Enquanto a lista está à vista, vê-se o que os outros riscaram; com a app escondida, para.
    WhileVisible {
        while (true) {
            vm.sync()
            delay(30.seconds)
        }
    }
    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                ListEvent.Arrived -> onArrived()
                ListEvent.SaveFailed -> snackbar.showSnackbar(getString(Res.string.list_save_failed))
                ListEvent.RefreshFailed -> snackbar.showSnackbar(getString(Res.string.refresh_failed))
                ListEvent.PutAwayFailed -> snackbar.showSnackbar(getString(Res.string.put_away_failed))
                ListEvent.ListChanged -> snackbar.showSnackbar(getString(Res.string.put_away_list_changed))
                is ListEvent.AlreadyInCart -> snackbar.showSnackbar(getString(Res.string.already_in_cart, event.name))
            }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(Res.string.tab_list)) }, actions = { MoreMenu(menu) }) },
        bottomBar = {
            if (state.tabs.isNotEmpty()) {
                BottomBar(state, onPutAway = { if (state.tickedText.isEmpty()) vm.putAway(emptySet()) else warning = state.tickedText })
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (canScanBarcodes && state.tabs.isNotEmpty()) {
                ScanFab { scanning = true }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                !state.loaded -> Unit
                state.tabs.isEmpty() -> NoLists(vm)
                else -> Lists(state, vm, onEdit = { editing = it }, onAssociate = { associating = it }, onRefresh = { askingUntil = true })
            }
        }
    }

    if (scanning) {
        ScanDialog(
            onCode = {
                scanning = false
                vm.scanned(it)
            },
            onDismiss = { scanning = false },
        )
    }
    when (val result = scan) {
        is ScanResult.Known -> PriceSheet(result, state, vm)
        is ScanResult.Unknown -> UnknownSheet(vm)
        is ScanResult.Identify -> IdentifySheet(result.code, onIdentified = vm::identified, onDismiss = vm::dismissScan)
        null -> Unit
    }

    if (askingUntil) {
        RefreshSheet(
            state.selected?.name.orEmpty(),
            busy = state.refreshing,
            onDismiss = { closeRefresh { askingUntil = false } },
        ) {
            vm.refreshMissing(it)
            closeRefresh { askingUntil = false }
        }
    }

    warning?.let { items ->
        FreeTextWarning(
            items,
            ticked = state.tickedEverywhere,
            busy = state.putting,
            onPutAway = {
                vm.putAway(items.map { it.id }.toSet())
                closePutAway { warning = null }
            },
            onDismiss = { closePutAway { warning = null } },
        )
    }

    associating?.let { item ->
        // Com rede, um produto que ainda não existe cria-se aqui (docs/fluxos.md, Criar onde se escolhe).
        ProductPickerSheet(
            state.products,
            initialQuery = item.name,
            onDismiss = { associating = null },
            onCreate = if (state.online) ({ name -> associating = null; creating = item to name }) else null,
        ) {
            vm.associate(item, it)
            associating = null
        }
    }
    creating?.let { (item, name) ->
        NewProductSheet(name, onCreated = { productId ->
            creating = null
            vm.associate(item, productId)
        }, onDismiss = { creating = null })
    }

    editing?.let { item ->
        // A versão atual do item: pode ter mudado com um pull enquanto o painel está aberto.
        val current = (state.groups.flatMap { it.items } + state.cart).firstOrNull { it.id == item.id }
        if (current == null) {
            editing = null
        } else {
            ItemSheet(current, state, vm, onDismiss = { editing = null }, onAssociate = {
                editing = null
                associating = current
            })
        }
    }
}

@Composable
private fun Lists(state: ListUi, vm: ListViewModel, onEdit: (ItemRow) -> Unit, onAssociate: (ItemRow) -> Unit, onRefresh: () -> Unit) {
    var cartOpen by rememberSaveable { mutableStateOf(true) }
    if (state.tabs.size > 1) {
        PrimaryScrollableTabRow(selectedTabIndex = state.tabs.indexOf(state.selected).coerceAtLeast(0), edgePadding = 8.dp) {
            state.tabs.forEach { tab ->
                Tab(
                    selected = tab == state.selected,
                    onClick = { vm.select(tab.id) },
                    text = { Text(if (tab.open > 0) "${tab.name}  ${tab.open}" else tab.name) },
                )
            }
        }
    }
    PullRefreshBox(vm.pullRefresh, Modifier.fillMaxSize()) {
        ReadableList(Modifier.fillMaxSize(), bottom = FAB_CLEARANCE) {
            if (!state.online && !state.web) item { Banner(Res.drawable.ic_cloud_off, stringResource(Res.string.list_offline_banner)) }
            item { AddField(state, vm) }
            items(state.suggestions, key = { "s-" + it.productId }) { suggestion ->
                ListRow(
                    supportingContent = suggestion.onList?.let { { Text(stringResource(Res.string.list_already_on, it)) } },
                    leadingContent = { Icon(painterResource(Res.drawable.ic_add), null) },
                    modifier = Modifier.clickable { vm.addProduct(suggestion.productId) },
                ) { ProductName(suggestion.name, suggestion.family) }
            }
            if (state.query.isNotBlank()) {
                item(key = "text") {
                    ListRow(
                        supportingContent = { Text(stringResource(Res.string.list_add_text_help)) },
                        leadingContent = { Icon(painterResource(Res.drawable.ic_edit_note), null) },
                        modifier = Modifier.clickable { vm.addText() },
                    ) { Text(stringResource(Res.string.list_add_text, state.query.trim())) }
                }
            }
            if (state.query.isBlank()) item(key = "refresh") { RefreshRow(state, onRefresh) }
            state.refreshed?.let { refreshed -> item(key = "refreshed") { RefreshedCard(refreshed, vm::dismissRefresh) } }
            if (state.groups.isEmpty() && state.cart.isEmpty() && state.query.isBlank()) {
                item { EmptyState(Res.drawable.ic_shopping_cart, stringResource(Res.string.list_empty_title), stringResource(Res.string.list_empty_text)) }
            }
            for (group in state.groups) {
                item(key = "g-" + group.category) { Section(group.category ?: stringResource(Res.string.list_no_category)) }
                items(group.items, key = { it.id }) { ItemLine(it, vm, onEdit, onAssociate, rowAnimation()) }
            }
            if (state.groups.isEmpty() && state.cart.isNotEmpty()) {
                item { Banner(Res.drawable.ic_shopping_cart, stringResource(Res.string.list_all_in_cart)) }
            }
            if (state.cart.isNotEmpty()) {
                item(key = "cart") {
                    Row(
                        Modifier.fillMaxWidth().clickable { cartOpen = !cartOpen }.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(Res.string.list_cart, state.cart.size),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(painterResource(if (cartOpen) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more), null)
                    }
                }
                if (cartOpen) items(state.cart, key = { it.id }) { ItemLine(it, vm, onEdit, onAssociate, rowAnimation()) }
            }
        }
    }
}

@Composable
private fun AddField(state: ListUi, vm: ListViewModel) {
    OutlinedTextField(
        value = state.query,
        onValueChange = vm::setQuery,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        placeholder = { Text(stringResource(Res.string.list_add_hint, state.selected?.name.orEmpty())) },
        leadingIcon = { Icon(painterResource(Res.drawable.ic_add), null) },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { vm.addTyped() }),
    )
}

/**
 * Um item: sem quantidade, diz qual é a embalagem ("1 embalagem · Mimosa 1 L"); em texto livre, tem o
 * atalho para o associar a um produto ([onAssociate]).
 */
@Composable
private fun ItemLine(item: ItemRow, vm: ListViewModel, onEdit: (ItemRow) -> Unit, onAssociate: (ItemRow) -> Unit, modifier: Modifier) {
    val details = buildList {
        when {
            item.productId == null -> add(stringResource(Res.string.list_free_text))
            item.amount != null -> add(item.amount.text())
            else -> {
                add(stringResource(Res.string.list_one_pack))
                listOfNotNull(item.packBrand, item.pack?.text()).joinToString(" ").ifEmpty { null }?.let(::add)
            }
        }
        item.note?.let(::add)
        if (item.inCart) {
            item.brand?.let(::add)
            item.price?.let { add(moneyText(it)) }
            when (item.cartedBy) {
                "" -> add(stringResource(Res.string.list_carted_by_you))
                null -> Unit
                else -> add(stringResource(Res.string.list_carted_by, item.cartedBy))
            }
        }
    }
    val tickLabel = stringResource(if (item.inCart) Res.string.list_untick else Res.string.list_tick, spokenName(item.name, item.family))
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(item.inCart, onCheckedChange = { vm.toggle(item) }, modifier = Modifier.semantics { contentDescription = tickLabel })
            if (item.productId == null) IconThumb(Res.drawable.ic_edit_note, Modifier.padding(start = 4.dp)) else ProductThumb(item.productId, item.name, Modifier.padding(start = 4.dp))
            // Os mesmos 16 dp entre a miniatura e o texto que as linhas da Despensa.
            Column(Modifier.weight(1f).clickable { onEdit(item) }.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
                ProductName(
                    item.name,
                    item.family,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (item.inCart) TextDecoration.LineThrough else null,
                    color = if (item.inCart) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when (item.highlight) {
                Highlight.New -> Highlighted(stringResource(Res.string.tag_new))
                Highlight.Updated -> Highlighted(stringResource(Res.string.tag_updated))
                null -> Unit
            }
            if (item.auto) {
                BoxWithConstraints {
                    val label = if (maxWidth >= 320.dp) Res.string.list_auto else Res.string.list_auto_short
                    Tag(stringResource(label), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer, Res.drawable.ic_auto_awesome)
                }
            }
        }
        // Numa linha à parte, alinhada com o texto: dentro da coluna, puxava o nome para cima da miniatura.
        if (item.productId == null && !item.inCart) {
            TextButton({ onAssociate(item) }, Modifier.padding(start = ITEM_TEXT_START - 12.dp)) { Text(stringResource(Res.string.list_associate)) }
        }
    }
}

/** Onde começa o texto de um item: a margem (4), a caixa de riscar (48), a miniatura (4 + 40) e o espaço (16). */
private val ITEM_TEXT_START = 112.dp

/**
 * Em baixo: o estado da sincronização (o que falta enviar, ou a hora do último pull) e, com itens
 * riscados, "Arrumar", que precisa de rede.
 */
@Composable
private fun BottomBar(state: ListUi, onPutAway: () -> Unit) {
    val lastPull = state.sync.lastPullMillis
    val (icon, text) = when {
        state.sync.syncing -> Res.drawable.ic_sync to stringResource(Res.string.list_syncing)
        state.pending > 0 -> Res.drawable.ic_cloud_off to pluralStringResource(Res.plurals.list_pending, state.pending, state.pending)
        !state.online -> Res.drawable.ic_cloud_off to stringResource(Res.string.list_offline)
        lastPull != null -> Res.drawable.ic_cloud_done to stringResource(Res.string.list_synced_at, timeText(lastPull))
        else -> null to null
    }
    if (icon == null && state.tickedEverywhere == 0) return
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null && text != null) {
                Icon(painterResource(icon), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.size(8.dp))
                Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (state.tickedEverywhere > 0) {
                if (state.online) {
                    Button(onPutAway, enabled = !state.putting) {
                        BusyContent(state.putting) {
                            Icon(painterResource(Res.drawable.ic_inventory), null, Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(pluralStringResource(Res.plurals.put_away_action, state.tickedEverywhere, state.tickedEverywhere))
                        }
                    }
                } else {
                    Button({}, enabled = false) { Text(stringResource(Res.string.put_away_needs_network)) }
                }
            }
        }
    }
}

/**
 * Antes de arrumar com texto livre riscado (docs/fluxos.md, percurso 2): esses itens saem da lista sem
 * entrar no stock, por isso mostram-se e só se arruma depois de a pessoa aceitar. "Cancelar" volta à
 * lista, onde se podem associar a um produto.
 */
@Composable
private fun FreeTextWarning(items: List<TickedText>, ticked: Int, busy: Boolean, onPutAway: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(Res.plurals.put_away_text_title, items.size, items.size)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(Res.drawable.ic_edit_note), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.size(8.dp))
                        Text(item.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                Spacer(Modifier.size(4.dp))
                Text(pluralStringResource(Res.plurals.put_away_text_body, items.size))
            }
        },
        confirmButton = { TextButton(onPutAway, enabled = !busy) { BusyContent(busy) { Text(pluralStringResource(Res.plurals.put_away_action, ticked, ticked)) } } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** Riscar lendo o código: a marca, a embalagem e o preço, já com o último preço nesta loja. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PriceSheet(result: ScanResult.Known, state: ListUi, vm: ListViewModel) {
    var price by rememberSaveable(result.barcodeId) { mutableStateOf(result.lastPrice?.perPack?.display().orEmpty()) }
    var perUnit by rememberSaveable(result.barcodeId) { mutableStateOf(false) }
    var invalid by remember(result.barcodeId) { mutableStateOf(false) }
    val tick = { if (!vm.tickScanned(price, perUnit)) invalid = true }
    ModalBottomSheet(onDismissRequest = vm::dismissScan) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProductName(result.name, result.family, style = MaterialTheme.typography.headlineSmall)
            val subtitle = listOfNotNull(result.brand, result.pack?.text(), state.selected?.name).joinToString(" · ")
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when {
                result.fromParent != null -> Note(stringResource(Res.string.price_variety, result.fromParent, result.name))
                result.fromList != null -> Note(stringResource(Res.string.price_moved, result.fromList))
                result.itemId == null -> Note(stringResource(Res.string.price_new_item))
            }
            val last = result.lastPrice
            val purchasedOn = last?.purchasedOn
            // O último preço como se está a escrever: pela embalagem ou por kg.
            val lastText = last?.let { l -> l.perUnit?.takeIf { perUnit }?.let { unitPriceText(it, result.dimension) } ?: l.perPack.text() }
            val help = when {
                lastText == null -> stringResource(Res.string.price_none)
                purchasedOn == null -> stringResource(Res.string.price_last_no_date, lastText)
                else -> stringResource(Res.string.price_last, lastText, dateText(purchasedOn))
            }
            PriceField(
                text = price,
                onText = {
                    price = it
                    invalid = false
                },
                perUnit = perUnit,
                onPerUnit = { perUnit = it },
                basis = result.packQty?.let { PriceBasis(Quantity.parse(it), result.pack, isPack = true) },
                dimension = result.dimension,
                label = stringResource(Res.string.price_field),
                invalid = invalid,
                help = help,
                imeAction = ImeAction.Done,
                keyboardActions = KeyboardActions(onDone = { tick() }),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({ vm.tickScanned("") }) { Text(stringResource(Res.string.tick_without_price)) }
                Button(tick) { Text(stringResource(Res.string.tick)) }
            }
        }
    }
}

/** Um código que a casa não conhece: fica como texto livre, riscado. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnknownSheet(vm: ListViewModel) {
    var text by rememberSaveable { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = vm::dismissScan) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.unknown_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(Res.string.unknown_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.unknown_field)) },
                placeholder = { Text(stringResource(Res.string.unknown_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { vm.addUnknown(text) }),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(vm::dismissScan) { Text(stringResource(Res.string.cancel)) }
                Button({ vm.addUnknown(text) }) { Text(stringResource(Res.string.unknown_add)) }
            }
        }
    }
}

/** Ao tocar num item: a quantidade, a nota, passar para outra lista ou apagar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItemSheet(item: ItemRow, state: ListUi, vm: ListViewModel, onDismiss: () -> Unit, onAssociate: () -> Unit) {
    var quantity by rememberSaveable(item.id) { mutableStateOf(item.amount?.value?.toString()?.replace('.', ',') ?: "") }
    var note by rememberSaveable(item.id) { mutableStateOf(item.note.orEmpty()) }
    var invalid by remember(item.id) { mutableStateOf(false) }
    val save = {
        if (vm.save(item, quantity, note)) onDismiss() else invalid = true
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProductName(item.name, item.family, style = MaterialTheme.typography.headlineSmall)
            when {
                item.productId == null -> {
                    Note(stringResource(Res.string.item_free_text_note))
                    OutlinedButton(onAssociate) { Text(stringResource(Res.string.list_associate)) }
                }
                item.auto -> Note(autoNote(item.why))
            }
            if (item.productId != null) {
                OutlinedTextField(
                    value = quantity,
                    onValueChange = {
                        quantity = it
                        invalid = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.item_quantity)) },
                    placeholder = { Text(stringResource(Res.string.list_one_pack)) },
                    suffix = item.amount?.let { { Text(unitLabel(it.unit)) } },
                    supportingText = { Text(stringResource(if (invalid) Res.string.item_quantity_invalid else Res.string.item_quantity_help)) },
                    isError = invalid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                )
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.item_note)) },
                placeholder = { Text(stringResource(Res.string.item_note_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({
                    vm.delete(item)
                    onDismiss()
                }) { Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error) }
                Button(save) { Text(stringResource(Res.string.save)) }
            }
            val others = state.tabs.filter { it.id != item.listId }
            if (others.isNotEmpty()) {
                HorizontalDivider()
                Text(stringResource(Res.string.item_not_here), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                others.forEach { list ->
                    ListRow(
                        leadingContent = { Icon(painterResource(Res.drawable.ic_swap_horiz), null) },
                        modifier = Modifier.clickable {
                            vm.move(item, list.id)
                            onDismiss()
                        },
                    ) { Text(stringResource(Res.string.item_move_to, list.name)) }
                }
            }
        }
    }
}

@Composable
private fun NoLists(vm: ListViewModel) {
    val name = stringResource(Res.string.prepare_list_default)
    EmptyState(Res.drawable.ic_shopping_cart, stringResource(Res.string.list_none_title), stringResource(Res.string.list_none_text)) {
        Button({ vm.createList(name) }) { Text(stringResource(Res.string.list_create_default, name)) }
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
private fun Banner(icon: DrawableResource, text: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.size(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(12.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** "Atualizar com o que falta" (docs/fluxos.md, percurso 6). Precisa de rede. */
@Composable
private fun RefreshRow(state: ListUi, onRefresh: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        AssistChip(
            onClick = onRefresh,
            label = { Text(stringResource(Res.string.refresh_action)) },
            // Enquanto atualiza, a roda fica no lugar do ícone.
            leadingIcon = { if (state.refreshing) BusyIcon(18.dp) else Icon(painterResource(Res.drawable.ic_event_upcoming), null, Modifier.size(18.dp)) },
            enabled = state.online && !state.refreshing,
        )
    }
}

/** O resumo do último "Atualizar com o que falta": até quando, e quantos itens novos, atualizados e retirados. */
@Composable
private fun RefreshedCard(refreshed: Refreshed, onClose: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.refresh_done, longDateText(LocalDate.parse(refreshed.until)).replaceFirstChar { it.lowercase() }), style = MaterialTheme.typography.titleSmall)
                val counts = listOf(
                    pluralStringResource(Res.plurals.refresh_created, refreshed.created, refreshed.created),
                    pluralStringResource(Res.plurals.refresh_updated, refreshed.updated, refreshed.updated),
                    pluralStringResource(Res.plurals.refresh_deleted, refreshed.deleted, refreshed.deleted),
                )
                Text(counts.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
            }
            IconAction(Res.drawable.ic_close, Res.string.close, onClose)
        }
    }
}

/** Porque um item automático tem esta quantidade, se este dispositivo o atualizou; senão, de onde veio. */
@Composable
private fun autoNote(why: AutoWhy?): String = when {
    why == null -> stringResource(Res.string.item_auto_note)
    why.toBuy == null -> stringResource(Res.string.item_auto_presence)
    else -> stringResource(
        Res.string.item_auto_why,
        why.missing?.text().orEmpty(),
        why.covered?.takeIf { it.value > Quantity.ZERO }?.text() ?: stringResource(Res.string.nothing),
        why.toBuy.text(),
    )
}

@Composable
private fun Highlighted(text: String) {
    Text(
        text,
        Modifier.padding(end = 4.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
    )
}

/**
 * "Até quando?" (docs/fluxos.md, percurso 6): 1 semana por omissão, como no servidor, 2 semanas, ou outro
 * dia até 61 dias depois de hoje. Os itens novos vão para [listName].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalTime::class)
@Composable
private fun RefreshSheet(listName: String, busy: Boolean, onDismiss: () -> Unit, onRefresh: (LocalDate) -> Unit) {
    val today = today()
    val oneWeek = today.shoppingThrough(1)
    val twoWeeks = today.shoppingThrough(2)
    var until by remember { mutableStateOf(oneWeek) }
    var choosing by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.refresh_action), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(Res.string.refresh_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(Res.string.refresh_until), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(until == oneWeek, { until = oneWeek }, label = { Text(stringResource(Res.string.refresh_one_week, dateText(oneWeek.toString()))) })
                FilterChip(until == twoWeeks, { until = twoWeeks }, label = { Text(stringResource(Res.string.refresh_two_weeks, dateText(twoWeeks.toString()))) })
                val other = until != oneWeek && until != twoWeeks
                FilterChip(other, { choosing = true }, label = { Text(if (other) dateText(until.toString()) else stringResource(Res.string.refresh_other)) })
            }
            Text(stringResource(Res.string.refresh_where, listName), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
                BusyButton({ onRefresh(until) }, busy, stringResource(Res.string.refresh_go))
            }
        }
    }
    if (choosing) {
        fun LocalDate.millis() = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        val last = today.plus(DatePeriod(days = 61))
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = until.millis(),
            selectableDates = object : SelectableDates {
                // O servidor aceita até 61 dias depois de hoje (docs/lista-de-compras.md, O que falta).
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in today.millis()..last.millis()
            },
        )
        DatePickerDialog(
            onDismissRequest = { choosing = false },
            confirmButton = {
                TextButton({
                    picker.selectedDateMillis?.let { until = Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date }
                    choosing = false
                }) { Text(stringResource(Res.string.choose)) }
            },
            dismissButton = { TextButton({ choosing = false }) { Text(stringResource(Res.string.cancel)) } },
        ) {
            // Desliza numa janela baixa, como no calendário do lote.
            DatePicker(picker, modifier = Modifier.verticalScroll(rememberScrollState()))
        }
    }
}
