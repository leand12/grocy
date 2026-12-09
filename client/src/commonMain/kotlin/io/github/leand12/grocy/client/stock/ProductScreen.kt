package io.github.leand12.grocy.client.stock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.action_adjust
import io.github.leand12.grocy.client.resources.action_buy
import io.github.leand12.grocy.client.resources.action_buy_amount
import io.github.leand12.grocy.client.resources.action_consume
import io.github.leand12.grocy.client.resources.action_consume_amount
import io.github.leand12.grocy.client.resources.action_finished
import io.github.leand12.grocy.client.resources.action_freeze
import io.github.leand12.grocy.client.resources.action_freeze_amount
import io.github.leand12.grocy.client.resources.action_move
import io.github.leand12.grocy.client.resources.action_on_list
import io.github.leand12.grocy.client.resources.action_open
import io.github.leand12.grocy.client.resources.action_open_amount
import io.github.leand12.grocy.client.resources.action_other
import io.github.leand12.grocy.client.resources.action_purchase_other
import io.github.leand12.grocy.client.resources.action_put_on_list
import io.github.leand12.grocy.client.resources.action_spoil
import io.github.leand12.grocy.client.resources.action_spoil_amount
import io.github.leand12.grocy.client.resources.action_thaw
import io.github.leand12.grocy.client.resources.action_thaw_amount
import io.github.leand12.grocy.client.resources.adjust_field
import io.github.leand12.grocy.client.resources.adjust_invalid
import io.github.leand12.grocy.client.resources.adjust_lot_text
import io.github.leand12.grocy.client.resources.adjust_presence_text
import io.github.leand12.grocy.client.resources.adjust_text
import io.github.leand12.grocy.client.resources.adjust_title
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.choose
import io.github.leand12.grocy.client.resources.clear_date
import io.github.leand12.grocy.client.resources.close
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_add_shopping_cart
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_chevron_right
import io.github.leand12.grocy.client.resources.ic_close
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_delete
import io.github.leand12.grocy.client.resources.ic_edit
import io.github.leand12.grocy.client.resources.ic_event
import io.github.leand12.grocy.client.resources.ic_expand_more
import io.github.leand12.grocy.client.resources.ic_lock_open
import io.github.leand12.grocy.client.resources.ic_remove
import io.github.leand12.grocy.client.resources.ic_remove_shopping_cart
import io.github.leand12.grocy.client.resources.ic_shopping_cart
import io.github.leand12.grocy.client.resources.ic_snowflake
import io.github.leand12.grocy.client.resources.ic_swap_horiz
import io.github.leand12.grocy.client.resources.ic_tune
import io.github.leand12.grocy.client.resources.ic_water_drop
import io.github.leand12.grocy.client.resources.item_quantity
import io.github.leand12.grocy.client.resources.lot_brand
import io.github.leand12.grocy.client.resources.lot_brand_help
import io.github.leand12.grocy.client.resources.lot_edit
import io.github.leand12.grocy.client.resources.lot_edit_history
import io.github.leand12.grocy.client.resources.lot_edit_title
import io.github.leand12.grocy.client.resources.lot_no_date
import io.github.leand12.grocy.client.resources.lot_no_pack
import io.github.leand12.grocy.client.resources.lot_note
import io.github.leand12.grocy.client.resources.lot_offline
import io.github.leand12.grocy.client.resources.lot_product
import io.github.leand12.grocy.client.resources.lot_purchased
import io.github.leand12.grocy.client.resources.lot_purchased_on
import io.github.leand12.grocy.client.resources.lot_store
import io.github.leand12.grocy.client.resources.move_all_here
import io.github.leand12.grocy.client.resources.move_title
import io.github.leand12.grocy.client.resources.move_what
import io.github.leand12.grocy.client.resources.other_invalid
import io.github.leand12.grocy.client.resources.other_text
import io.github.leand12.grocy.client.resources.other_title
import io.github.leand12.grocy.client.resources.other_too_much
import io.github.leand12.grocy.client.resources.other_unit
import io.github.leand12.grocy.client.resources.product_edit
import io.github.leand12.grocy.client.resources.product_frozen
import io.github.leand12.grocy.client.resources.product_keep
import io.github.leand12.grocy.client.resources.product_lots
import io.github.leand12.grocy.client.resources.product_lots_hint
import io.github.leand12.grocy.client.resources.product_minimum
import io.github.leand12.grocy.client.resources.product_more
import io.github.leand12.grocy.client.resources.product_no_lots
import io.github.leand12.grocy.client.resources.product_none
import io.github.leand12.grocy.client.resources.product_offline
import io.github.leand12.grocy.client.resources.product_opened
import io.github.leand12.grocy.client.resources.product_variety_of
import io.github.leand12.grocy.client.resources.purchase_action
import io.github.leand12.grocy.client.resources.purchase_due
import io.github.leand12.grocy.client.resources.purchase_frozen
import io.github.leand12.grocy.client.resources.purchase_location
import io.github.leand12.grocy.client.resources.purchase_no_due
import io.github.leand12.grocy.client.resources.purchase_text
import io.github.leand12.grocy.client.resources.purchase_title
import io.github.leand12.grocy.client.resources.put_list_none
import io.github.leand12.grocy.client.resources.put_list_text
import io.github.leand12.grocy.client.resources.put_list_title
import io.github.leand12.grocy.client.resources.save
import io.github.leand12.grocy.client.resources.stock_absent
import io.github.leand12.grocy.client.resources.stock_amount_of
import io.github.leand12.grocy.client.resources.stock_frozen
import io.github.leand12.grocy.client.resources.stock_opened
import io.github.leand12.grocy.client.resources.stock_present
import io.github.leand12.grocy.client.resources.variety_unknown
import io.github.leand12.grocy.client.ui.DueTag
import io.github.leand12.grocy.client.ui.FAB_CLEARANCE
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.SectionHeader
import io.github.leand12.grocy.client.ui.Thumb
import io.github.leand12.grocy.client.ui.dateText
import io.github.leand12.grocy.client.ui.display
import io.github.leand12.grocy.client.ui.dueText
import io.github.leand12.grocy.client.ui.longDateText
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.client.ui.unitLabel
import io.github.leand12.grocy.units.Quantity
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Os painéis da ficha. */
private enum class ProductSheet { Move, Adjust, Other, Purchase, PutOnList }

/** Os painéis de um lote: as ações dele, e os que essas ações abrem. */
private sealed interface LotSheet {
    val lotId: String

    data class Actions(override val lotId: String) : LotSheet

    data class Move(override val lotId: String) : LotSheet

    data class Adjust(override val lotId: String) : LotSheet

    data class Edit(override val lotId: String) : LotSheet
}

/** As datas de um lote que se corrigem. */
private enum class LotDate { Due, Purchased }

/**
 * A ficha rápida de um produto (docs/fluxos.md, percursos 3 e 4): quanto há, as ações e os lotes.
 * Sem rede, o stock vê-se, mas só "Pôr na lista" funciona. [inPane] é a ficha ao lado da Despensa, num
 * ecrã largo, que se fecha em vez de voltar atrás.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProductScreen(
    route: ProductRoute,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onProduct: (String) -> Unit,
    fab: @Composable () -> Unit,
    inPane: Boolean = false,
    vm: ProductViewModel = koinViewModel(key = route.toString()) { parametersOf(route) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalMessages.current.host
    var sheet by remember { mutableStateOf<ProductSheet?>(null) }
    var lotSheet by remember { mutableStateOf<LotSheet?>(null) }
    StockSnackbars(vm.actions, snackbar)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    // Ao lado da Despensa, a ficha fecha-se em vez de se voltar atrás.
                    IconButton(onBack) {
                        if (inPane) Icon(painterResource(Res.drawable.ic_close), stringResource(Res.string.close))
                        else Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.back))
                    }
                },
                actions = { IconButton({ onEdit(route.id) }) { Icon(painterResource(Res.drawable.ic_edit), stringResource(Res.string.product_edit)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = fab,
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        if (!state.loaded) return@Scaffold
        ReadableList(Modifier.fillMaxSize().padding(padding), bottom = FAB_CLEARANCE) {
            item { Header(state, onParent = { state.parentId?.let(onProduct) }) }
            item {
                ActionRow(
                    state,
                    onAction = { action ->
                        when (action) {
                            ProductAction.Move -> sheet = ProductSheet.Move
                            ProductAction.Adjust -> sheet = ProductSheet.Adjust
                            ProductAction.PutOnList -> sheet = ProductSheet.PutOnList
                            else -> vm.act(action)
                        }
                    },
                    onOther = { sheet = ProductSheet.Other },
                    onPurchase = { sheet = ProductSheet.Purchase },
                )
            }
            if (!state.online) item { InfoNote(stringResource(Res.string.product_offline), Res.drawable.ic_cloud_off) }
            item { SectionHeader(stringResource(Res.string.product_lots), stringResource(Res.string.product_lots_hint).takeIf { state.lots.isNotEmpty() }) }
            if (state.lots.isEmpty()) {
                item {
                    Text(
                        stringResource(Res.string.product_no_lots),
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val today = today()
            items(state.lots, key = { it.id }) { lot ->
                // Tocar num lote mexe só nele: gastar o do Pingo Doce antes do Continente, ou corrigi-lo.
                ListItem(
                    headlineContent = { Text(lotAmount(lot)) },
                    supportingContent = { Text(listOfNotNull(lotVariety(lot), lot.location, dueText(lot.dueDate, today), lot.brand ?: lot.store).joinToString(" · ")) },
                    // A seta diz que a linha abre o painel do lote.
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            lot.dueDate?.takeIf { lot.tone != null }?.let { DueTag(it, lot.tone) }
                            Icon(painterResource(Res.drawable.ic_chevron_right), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    modifier = Modifier.clickable { lotSheet = LotSheet.Actions(lot.id) },
                )
            }
        }
    }

    when (sheet) {
        ProductSheet.Move -> {
            val what = state.moving?.let { stringResource(Res.string.stock_amount_of, it.text(), state.name.replaceFirstChar { c -> c.lowercase() }) } ?: state.name
            MoveSheet(what, state.places, onDismiss = { sheet = null }) {
                vm.moveTo(it)
                sheet = null
            }
        }
        ProductSheet.Adjust -> AdjustSheet(state.name, state.presence, state.totalInDisplay, state.displayUnit, vm::adjust, vm::adjustPresence, onDismiss = { sheet = null })
        ProductSheet.Other -> OtherSheet(state, vm, onDismiss = { sheet = null })
        ProductSheet.Purchase -> PurchaseSheet(state, vm, onDismiss = { sheet = null })
        ProductSheet.PutOnList -> PutOnListSheet(state.name, state.lists, onDismiss = { sheet = null }) {
            vm.putOnList(it)
            sheet = null
        }
        null -> Unit
    }

    // Um lote que acabou entretanto deixa de ter painel.
    val open = lotSheet
    val lot = open?.let { o -> state.lots.firstOrNull { it.id == o.lotId } }
    if (open != null && lot != null) {
        val close = { lotSheet = null }
        when (open) {
            is LotSheet.Actions -> LotActionsSheet(
                state,
                lot,
                onDismiss = close,
                onAction = {
                    vm.actOnLot(lot.id, it)
                    close()
                },
                onMove = { lotSheet = LotSheet.Move(lot.id) },
                onAdjust = { lotSheet = LotSheet.Adjust(lot.id) },
                onEdit = { lotSheet = LotSheet.Edit(lot.id) },
            )
            is LotSheet.Move -> {
                val what = lot.amount?.let { stringResource(Res.string.stock_amount_of, it.text(), state.name.replaceFirstChar { c -> c.lowercase() }) } ?: state.name
                MoveSheet(what, state.places.map { it.copy(possible = it.id != lot.locationId) }, onDismiss = close) {
                    vm.moveLot(lot.id, it)
                    close()
                }
            }
            is LotSheet.Adjust -> AdjustSheet(
                state.name,
                presence = false,
                current = lot.inDisplay,
                // Um lote congelado mostra-se, e acerta-se, na unidade base.
                unit = if (lot.frozen) state.baseUnit else state.displayUnit,
                onAdjust = { vm.adjustLot(lot.id, it) },
                onPresence = {},
                onDismiss = close,
                text = stringResource(Res.string.adjust_lot_text),
            )
            is LotSheet.Edit -> LotEditSheet(state, lot, onDismiss = close) {
                vm.editLot(lot.id, it)
                close()
            }
        }
    }
}

@Composable
private fun Header(state: ProductUi, onParent: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            // O congelado conta-se à parte (docs/fluxos.md, Regras comuns); só é o título quando é tudo o que há.
            val frozen = state.frozen?.let { stringResource(Res.string.product_frozen, it.text()) }
            val main = state.packs?.text() ?: state.total?.text()
            val headline = when {
                !state.inStock -> stringResource(Res.string.stock_absent)
                state.presence -> stringResource(Res.string.stock_present)
                else -> main ?: frozen.orEmpty()
            }
            // Uma variedade liga ao pai, que mostra a família toda.
            state.parentName?.let { parent ->
                TextButton(onParent, contentPadding = PaddingValues(0.dp)) { Text(stringResource(Res.string.product_variety_of, parent)) }
            }
            // Em embalagens, o texto é mais comprido: "8 × 330 ml + 6 × 200 ml".
            Text(headline, style = if (state.packs != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge)
            val details = buildList {
                if (state.packs != null) state.total?.let { add(it.text()) }
                if (main != null) frozen?.let { add(it) }
                state.opened?.let { add(stringResource(Res.string.product_opened, it.text())) }
                state.minimum?.let { add(stringResource(Res.string.product_minimum, it.text())) }
                if (state.presence && state.keepInStock) add(stringResource(Res.string.product_keep))
            }.ifEmpty { listOfNotNull(state.category) }
            if (details.isNotEmpty()) {
                Text(details.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.code?.let { code ->
                Text(
                    listOfNotNull(state.brand, state.pack?.text(), code).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // A imagem da embalagem, inteira (as fotografias das embalagens não se cortam); sem ela, a inicial, como nas listas.
        Thumb(state.imageId, state.name, size = 96.dp, contentScale = ContentScale.Fit)
    }
}

/**
 * As ações da ficha (docs/fluxos.md, percurso 3): as duas primeiras que se podem usar ficam à vista, a
 * primeira em destaque (a última usada); as outras, e as de outra quantidade, ficam em "Mais". Deitar
 * fora vem no fim, a vermelho. Sem rede, só "Pôr na lista" funciona, por isso é a que fica à vista.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionRow(state: ProductUi, onAction: (ProductAction) -> Unit, onOther: () -> Unit, onPurchase: () -> Unit) {
    val usable = { button: ActionButton -> button.enabled && !(state.busy && button.action != ProductAction.PutOnList) }
    // Escolhidas sem contar com uma operação a correr, para os botões não mudarem de sítio enquanto ela dura.
    val shown = state.actions.filter { it.enabled }.take(2).ifEmpty { state.actions.take(1) }
    val (spoil, rest) = (state.actions - shown.toSet()).partition { it.action == ProductAction.Spoil }
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        shown.forEachIndexed { i, button ->
            val (icon, label) = actionContent(button, state)
            if (i == 0) {
                Button({ onAction(button.action) }, enabled = usable(button)) { ButtonContent(icon, label) }
            } else {
                FilledTonalButton({ onAction(button.action) }, enabled = usable(button)) { ButtonContent(icon, label) }
            }
        }
        Box {
            var open by remember { mutableStateOf(false) }
            OutlinedButton({ open = true }) {
                Text(stringResource(Res.string.product_more))
                Icon(painterResource(Res.drawable.ic_expand_more), null, Modifier.size(18.dp))
            }
            DropdownMenu(open, onDismissRequest = { open = false }) {
                val pick = { action: () -> Unit ->
                    open = false
                    action()
                }
                rest.forEach { button ->
                    val (icon, label) = actionContent(button, state)
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = { pick { onAction(button.action) } },
                        leadingIcon = { Icon(painterResource(icon), null) },
                        enabled = usable(button),
                    )
                }
                if (!state.presence) {
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.action_other)) },
                        onClick = { pick(onOther) },
                        enabled = state.online && state.inStock && !state.busy,
                    )
                    // Também sem stock: é assim que entram os legumes da horta.
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.action_purchase_other)) },
                        onClick = { pick(onPurchase) },
                        enabled = state.online && !state.busy,
                    )
                }
                spoil.forEach { button ->
                    val (icon, label) = actionContent(button, state)
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(label, color = if (usable(button)) MaterialTheme.colorScheme.error else Color.Unspecified) },
                        onClick = { pick { onAction(button.action) } },
                        leadingIcon = { Icon(painterResource(icon), null, tint = if (usable(button)) MaterialTheme.colorScheme.error else LocalContentColor.current) },
                        enabled = usable(button),
                    )
                }
            }
        }
    }
}

/** O ícone e o texto de uma ação ("Gastar 1 L"). */
@Composable
private fun actionContent(button: ActionButton, state: ProductUi): Pair<DrawableResource, String> {
    val amount = button.amount?.text()
    return when (button.action) {
        ProductAction.Consume -> if (state.presence) {
            Res.drawable.ic_remove_shopping_cart to stringResource(Res.string.action_finished)
        } else {
            Res.drawable.ic_remove to (amount?.let { stringResource(Res.string.action_consume_amount, it) } ?: stringResource(Res.string.action_consume))
        }
        ProductAction.Open -> Res.drawable.ic_lock_open to (amount?.let { stringResource(Res.string.action_open_amount, it) } ?: stringResource(Res.string.action_open))
        ProductAction.Purchase -> Res.drawable.ic_add to (amount?.let { stringResource(Res.string.action_buy_amount, it) } ?: stringResource(Res.string.action_buy))
        ProductAction.Spoil -> Res.drawable.ic_delete to (amount?.let { stringResource(Res.string.action_spoil_amount, it) } ?: stringResource(Res.string.action_spoil))
        ProductAction.Move -> Res.drawable.ic_swap_horiz to stringResource(Res.string.action_move)
        ProductAction.Freeze -> Res.drawable.ic_snowflake to (amount?.let { stringResource(Res.string.action_freeze_amount, it) } ?: stringResource(Res.string.action_freeze))
        ProductAction.Thaw -> Res.drawable.ic_water_drop to (amount?.let { stringResource(Res.string.action_thaw_amount, it) } ?: stringResource(Res.string.action_thaw))
        ProductAction.Adjust -> Res.drawable.ic_tune to stringResource(Res.string.action_adjust)
        ProductAction.PutOnList -> state.onList?.let { Res.drawable.ic_shopping_cart to stringResource(Res.string.action_on_list, it) }
            ?: (Res.drawable.ic_add_shopping_cart to stringResource(Res.string.action_put_on_list))
    }
}

@Composable
private fun ButtonContent(icon: DrawableResource, label: String) {
    Icon(painterResource(icon), null, Modifier.size(18.dp))
    Spacer(Modifier.size(8.dp))
    Text(label)
}

/** Mudar [what] ("1 L de leite") para um dos [places]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoveSheet(what: String, places: List<Place>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(stringResource(Res.string.move_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(Res.string.move_what, what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            places.forEach { place ->
                ListItem(
                    headlineContent = { Text(place.name) },
                    supportingContent = if (place.possible) null else ({ Text(stringResource(Res.string.move_all_here)) }),
                    leadingContent = { Icon(painterResource(Res.drawable.ic_swap_horiz), null) },
                    colors = SheetItemColors,
                    modifier = if (place.possible) Modifier.clickable { onPick(place.id) } else Modifier,
                )
            }
        }
    }
}

/** Acertar: diz-se quanto há agora, em [unit], ou se há. [current] começa preenchido; [text] explica o que se acerta. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdjustSheet(
    name: String,
    presence: Boolean,
    current: Quantity?,
    unit: UnitDto?,
    onAdjust: (String) -> Boolean,
    onPresence: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    text: String = stringResource(Res.string.adjust_text),
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(stringResource(Res.string.adjust_title, name), style = MaterialTheme.typography.headlineSmall)
            if (presence) {
                Text(stringResource(Res.string.adjust_presence_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    FilledTonalButton({
                        onPresence(false)
                        onDismiss()
                    }) { Text(stringResource(Res.string.stock_absent)) }
                    Button({
                        onPresence(true)
                        onDismiss()
                    }) { Text(stringResource(Res.string.stock_present)) }
                }
                return@SheetColumn
            }
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            var value by rememberSaveable { mutableStateOf(current?.display().orEmpty()) }
            var invalid by remember { mutableStateOf(false) }
            val go = { if (onAdjust(value)) onDismiss() else invalid = true }
            OutlinedTextField(
                value = value,
                onValueChange = {
                    value = it
                    invalid = false
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.adjust_field)) },
                suffix = unit?.let { { Text(unitLabel(it)) } },
                supportingText = if (invalid) ({ Text(stringResource(Res.string.adjust_invalid)) }) else null,
                isError = invalid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { go() }),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
                Button(go) { Text(stringResource(Res.string.action_adjust)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun OtherSheet(state: ProductUi, vm: ProductViewModel, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(stringResource(Res.string.other_title, state.name), style = MaterialTheme.typography.headlineSmall)
            // Gastar também tira dos congelados, por isso contam no que há.
            val has = listOfNotNull(state.total?.text(), state.frozen?.let { stringResource(Res.string.product_frozen, it.text()) })
                .joinToString(" · ").ifEmpty { null }
            has?.let { Text(stringResource(Res.string.other_text, it), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            var unitId by rememberSaveable { mutableStateOf(state.displayUnit?.id ?: state.units.firstOrNull()?.id) }
            var value by rememberSaveable { mutableStateOf("") }
            var error by remember { mutableStateOf<String?>(null) }
            val invalidText = stringResource(Res.string.other_invalid)
            val tooMuch = has?.let { stringResource(Res.string.other_too_much, it) }
            val go = { spoiled: Boolean ->
                when (val check = vm.consumeOther(value, unitId ?: "", spoiled)) {
                    OtherCheck.Ok -> onDismiss()
                    OtherCheck.Invalid -> error = invalidText
                    is OtherCheck.TooMuch -> error = tooMuch
                }
            }
            Text(stringResource(Res.string.other_unit), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.units.forEach { unit ->
                    FilterChip(selected = unit.id == unitId, onClick = { unitId = unit.id }, label = { Text(unitLabel(unit)) })
                }
            }
            OutlinedTextField(
                value = value,
                onValueChange = {
                    value = it
                    error = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.item_quantity)) },
                suffix = state.units.firstOrNull { it.id == unitId }?.let { { Text(unitLabel(it)) } },
                supportingText = error?.let { { Text(it) } },
                isError = error != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { go(false) }),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton({ go(true) }) { Text(stringResource(Res.string.action_spoil)) }
                Button({ go(false) }) { Text(stringResource(Res.string.action_consume)) }
            }
        }
    }
}

/**
 * Comprar outra quantidade (docs/fluxos.md, percurso 3): quanto, numa unidade do produto, a validade
 * (por omissão, hoje mais os dias do produto) e onde fica (por omissão, o sítio do produto). O que já vem
 * congelado propõe a validade e o sítio de congelado, que também se podem mudar.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalTime::class)
@Composable
private fun PurchaseSheet(state: ProductUi, vm: ProductViewModel, onDismiss: () -> Unit) {
    var unitId by rememberSaveable { mutableStateOf(state.displayUnit?.id ?: state.units.firstOrNull()?.id) }
    var value by rememberSaveable { mutableStateOf("") }
    var frozen by rememberSaveable { mutableStateOf(state.purchaseFrozen) }
    var due by rememberSaveable { mutableStateOf((if (frozen) state.frozenDueDate else state.defaultDueDate)?.toString()) }
    var locationId by rememberSaveable { mutableStateOf(if (frozen) state.frozenLocationId else state.defaultLocationId) }
    var picking by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    val go = {
        if (vm.purchaseOther(value, unitId ?: "", due?.let(LocalDate::parse), locationId, frozen)) onDismiss() else invalid = true
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetColumn {
                Text(stringResource(Res.string.purchase_title, state.name), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(Res.string.purchase_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(Res.string.other_unit), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.units.forEach { unit -> FilterChip(unit.id == unitId, { unitId = unit.id }, label = { Text(unitLabel(unit)) }) }
                }
                OutlinedTextField(
                    value = value,
                    onValueChange = {
                        value = it
                        invalid = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.item_quantity)) },
                    suffix = state.units.firstOrNull { it.id == unitId }?.let { { Text(unitLabel(it)) } },
                    supportingText = if (invalid) ({ Text(stringResource(Res.string.other_invalid)) }) else null,
                    isError = invalid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { go() }),
                )
                // Mudar o estado propõe outra vez a validade e o sítio, os de compra ou os de congelado.
                FilterChip(
                    frozen,
                    {
                        frozen = !frozen
                        due = (if (frozen) state.frozenDueDate else state.defaultDueDate)?.toString()
                        locationId = if (frozen) state.frozenLocationId else state.defaultLocationId
                    },
                    label = { Text(stringResource(Res.string.purchase_frozen)) },
                    leadingIcon = { Icon(painterResource(Res.drawable.ic_snowflake), null, Modifier.size(18.dp)) },
                )
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.purchase_due)) },
                    supportingContent = { Text(due?.let { longDateText(LocalDate.parse(it)) } ?: stringResource(Res.string.purchase_no_due)) },
                    leadingContent = { Icon(painterResource(Res.drawable.ic_event), null) },
                    colors = SheetItemColors,
                    modifier = Modifier.clickable { picking = true },
                )
                if (state.places.isNotEmpty()) {
                    Text(stringResource(Res.string.purchase_location), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.places.forEach { place -> FilterChip(place.id == locationId, { locationId = place.id }, label = { Text(place.name) }) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
                    Button(go, enabled = value.isNotBlank() && unitId != null) { Text(stringResource(Res.string.purchase_action)) }
                }
            }
        }
    }
    if (picking) {
        DateDialog(due, stringResource(Res.string.purchase_due), stringResource(Res.string.clear_date), onDismiss = { picking = false }) { due = it }
    }
}

/**
 * O painel de um lote (docs/fluxos.md, percurso 3): de onde veio e as ações só sobre ele. Gastar tira o
 * que o botão rápido tiraria; deitar fora e mudar de sítio levam o lote inteiro.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LotActionsSheet(
    state: ProductUi,
    lot: LotLine,
    onDismiss: () -> Unit,
    onAction: (LotAction) -> Unit,
    onMove: () -> Unit,
    onAdjust: () -> Unit,
    onEdit: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            // A embalagem do lote, para distinguir a Super Bock mini da de 33 cl.
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Thumb(lot.imageId, lot.variety ?: state.name, size = 64.dp, contentScale = ContentScale.Fit)
                Column {
                    Text(lotVariety(lot) ?: state.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(lotAmount(lot), style = MaterialTheme.typography.headlineSmall)
                }
            }
            Column {
                Text(listOfNotNull(lot.location, dueText(lot.dueDate, today())).joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                val origin = listOfNotNull(lot.store, lot.purchasedOn?.let { stringResource(Res.string.lot_purchased, dateText(it)) }, lot.brand)
                if (origin.isNotEmpty()) Text(origin.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                lot.note?.let { Text(it) }
            }
            val enabled = state.online && !state.busy
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.presence) {
                    LotButton(Res.drawable.ic_remove_shopping_cart, stringResource(Res.string.action_finished), enabled) { onAction(LotAction.Consume) }
                } else {
                    val consume = lot.quick?.let { stringResource(Res.string.action_consume_amount, it.text()) } ?: stringResource(Res.string.action_consume)
                    LotButton(Res.drawable.ic_remove, consume, enabled && lot.quick != null) { onAction(LotAction.Consume) }
                }
                if (!lot.opened) {
                    val open = lot.pack?.let { stringResource(Res.string.action_open_amount, it.text()) } ?: stringResource(Res.string.action_open)
                    LotButton(Res.drawable.ic_lock_open, open, enabled) { onAction(LotAction.Open) }
                }
                // Congelar e descongelar levam o lote inteiro, como mudar de sítio.
                if (lot.frozen) {
                    val thaw = lot.amount?.let { stringResource(Res.string.action_thaw_amount, it.text()) } ?: stringResource(Res.string.action_thaw)
                    LotButton(Res.drawable.ic_water_drop, thaw, enabled) { onAction(LotAction.Thaw) }
                } else {
                    val freeze = lot.amount?.let { stringResource(Res.string.action_freeze_amount, it.text()) } ?: stringResource(Res.string.action_freeze)
                    LotButton(Res.drawable.ic_snowflake, freeze, enabled) { onAction(LotAction.Freeze) }
                }
                val spoil = lot.amount?.let { stringResource(Res.string.action_spoil_amount, it.text()) } ?: stringResource(Res.string.action_spoil)
                LotButton(Res.drawable.ic_delete, spoil, enabled) { onAction(LotAction.Spoil) }
                LotButton(Res.drawable.ic_swap_horiz, stringResource(Res.string.action_move), enabled && state.places.any { it.id != lot.locationId }, onMove)
                if (!state.presence) LotButton(Res.drawable.ic_tune, stringResource(Res.string.action_adjust), enabled, onAdjust)
                LotButton(Res.drawable.ic_edit, stringResource(Res.string.lot_edit), enabled, onEdit)
            }
            if (!state.online) Text(stringResource(Res.string.lot_offline), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LotButton(icon: DrawableResource, label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(onClick, enabled = enabled) { ButtonContent(icon, label) }
}

/**
 * Corrigir um lote (docs/stock.md, Editar um lote): a validade, a data de compra, a loja (ou a origem,
 * "Horta da avó"), a embalagem (o código de barras) e a nota. A quantidade, o sítio e a abertura mudam pelas operações.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LotEditSheet(state: ProductUi, lot: LotLine, onDismiss: () -> Unit, onSave: (LotEdit) -> Unit) {
    var due by rememberSaveable(lot.id) { mutableStateOf(lot.dueDate) }
    var purchased by rememberSaveable(lot.id) { mutableStateOf(lot.purchasedOn) }
    var storeId by rememberSaveable(lot.id) { mutableStateOf(lot.storeId) }
    var productId by rememberSaveable(lot.id) { mutableStateOf(lot.productId) }
    var barcodeId by rememberSaveable(lot.id) { mutableStateOf(lot.barcodeId) }
    var note by rememberSaveable(lot.id) { mutableStateOf(lot.note.orEmpty()) }
    var picking by remember { mutableStateOf<LotDate?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetColumn {
                Text(stringResource(Res.string.lot_edit_title, state.name), style = MaterialTheme.typography.headlineSmall)
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.purchase_due)) },
                    supportingContent = { Text(due?.let { longDateText(LocalDate.parse(it)) } ?: stringResource(Res.string.purchase_no_due)) },
                    leadingContent = { Icon(painterResource(Res.drawable.ic_event), null) },
                    colors = SheetItemColors,
                    modifier = Modifier.clickable { picking = LotDate.Due },
                )
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.lot_purchased_on)) },
                    supportingContent = { Text(purchased?.let { longDateText(LocalDate.parse(it)) } ?: stringResource(Res.string.lot_no_date)) },
                    leadingContent = { Icon(painterResource(Res.drawable.ic_event), null) },
                    colors = SheetItemColors,
                    modifier = Modifier.clickable { picking = LotDate.Purchased },
                )
                if (state.stores.isNotEmpty()) {
                    Text(stringResource(Res.string.lot_store), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(storeId == null, { storeId = null }, label = { Text(stringResource(Res.string.product_none)) })
                        state.stores.forEach { store -> FilterChip(store.id == storeId, { storeId = store.id }, label = { Text(store.name) }) }
                    }
                }
                // Numa família, o lote muda para outro produto dela ("afinal era roxa"); a marca tem de ser do produto novo.
                if (state.family.isNotEmpty()) {
                    Text(stringResource(Res.string.lot_product), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.family.forEach { member ->
                            FilterChip(member.id == productId, {
                                productId = member.id
                                if (state.brands[member.id].orEmpty().none { it.id == barcodeId }) barcodeId = null
                            }, label = { Text(member.name) })
                        }
                    }
                }
                val brands = state.brands[productId].orEmpty()
                if (brands.isNotEmpty()) {
                    // Chama-se embalagem porque é o código de barras que se escolhe: a mesma marca tem várias.
                    Column {
                        Text(stringResource(Res.string.lot_brand), style = MaterialTheme.typography.labelLarge)
                        Text(stringResource(Res.string.lot_brand_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(barcodeId == null, { barcodeId = null }, label = { Text(stringResource(Res.string.lot_no_pack)) })
                        // A marca e o conteúdo ("Super Bock · 20 cl"); se ainda houver dois iguais, os últimos algarismos do código.
                        val labels = brands.associate { brand -> brand.id to listOfNotNull(brand.name, brand.pack?.text()).joinToString(" · ") }
                        brands.forEach { brand ->
                            val label = labels.getValue(brand.id)
                            val shown = if (labels.values.count { it == label } > 1) "$label · …${brand.code.takeLast(4)}" else label
                            FilterChip(brand.id == barcodeId, { barcodeId = brand.id }, label = { Text(shown) })
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.lot_note)) },
                )
                Text(stringResource(Res.string.lot_edit_history), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
                    Button({
                        onSave(LotEdit(productId, due?.let(LocalDate::parse), purchased?.let(LocalDate::parse), storeId, barcodeId, note))
                    }, enabled = state.online && !state.busy) { Text(stringResource(Res.string.save)) }
                }
            }
        }
    }
    when (picking) {
        LotDate.Due -> DateDialog(due, stringResource(Res.string.purchase_due), stringResource(Res.string.clear_date), onDismiss = { picking = null }) { due = it }
        LotDate.Purchased -> DateDialog(purchased, stringResource(Res.string.lot_purchased_on), stringResource(Res.string.lot_no_date), onDismiss = { picking = null }) {
            purchased = it
        }
        null -> Unit
    }
}

/**
 * O calendário de uma data em ISO 8601. [clearLabel] limpa-a ("Sem validade"), se ela existir. O
 * calendário trabalha em milissegundos UTC à meia-noite.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalTime::class)
@Composable
private fun DateDialog(initial: String?, title: String, clearLabel: String, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    val picker = rememberDatePickerState(initialSelectedDateMillis = initial?.let { LocalDate.parse(it).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() })
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                picker.selectedDateMillis?.let { onPick(Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date.toString()) }
                onDismiss()
            }) { Text(stringResource(Res.string.choose)) }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton({
                        onPick(null)
                        onDismiss()
                    }) { Text(clearLabel) }
                }
                TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
            }
        },
    ) {
        DatePicker(picker, title = { Text(title, Modifier.padding(start = 24.dp, top = 16.dp)) })
    }
}

/** Escolher a lista onde pôr um produto, sem quantidade (conta como uma embalagem). */
@Composable
internal fun PutOnListSheet(name: String, lists: List<Choice>, onDismiss: () -> Unit, onPick: (String) -> Unit) =
    ListPickerSheet(stringResource(Res.string.put_list_title), stringResource(Res.string.put_list_text, name), lists, onDismiss, onPick)

/** Escolher uma lista de compras. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ListPickerSheet(title: String, text: String, lists: List<Choice>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            if (lists.isEmpty()) {
                Text(stringResource(Res.string.put_list_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@SheetColumn
            }
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            lists.forEach { list ->
                ListItem(
                    headlineContent = { Text(list.name) },
                    leadingContent = { Icon(painterResource(Res.drawable.ic_shopping_cart), null) },
                    colors = SheetItemColors,
                    modifier = Modifier.clickable { onPick(list.id) },
                )
            }
        }
    }
}

/** Dentro de um painel, as linhas ficam sem fundo próprio. */
internal val SheetItemColors: ListItemColors
    @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

/** O conteúdo de um painel em baixo, com as margens de todos. */
@Composable
internal fun SheetColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

/** Quanto tem um lote e em que estado: "400 g · aberto · congelado". */
@Composable
private fun lotAmount(lot: LotLine): String = listOfNotNull(
    lot.amount?.text() ?: stringResource(Res.string.stock_present),
    stringResource(Res.string.stock_opened).takeIf { lot.opened },
    stringResource(Res.string.stock_frozen).takeIf { lot.frozen },
).joinToString(" · ")

/** A variedade de um lote na ficha de um pai: o nome dela, ou "Variedade desconhecida" num lote do próprio pai. */
@Composable
private fun lotVariety(lot: LotLine): String? = lot.variety ?: stringResource(Res.string.variety_unknown).takeIf { lot.unknownVariety }
