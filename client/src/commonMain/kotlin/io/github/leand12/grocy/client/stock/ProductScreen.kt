package io.github.leand12.grocy.client.stock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.parsePrice
import io.github.leand12.grocy.client.data.pricePer
import io.github.leand12.grocy.client.data.priceQty
import io.github.leand12.grocy.client.data.unitPriceQty
import io.github.leand12.grocy.client.data.OpeningPreview
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_kitchen
import io.github.leand12.grocy.client.resources.lot_review_reached
import io.github.leand12.grocy.client.ui.dueIcon
import io.github.leand12.grocy.client.ui.dueColor
import androidx.compose.ui.graphics.takeOrElse
import io.github.leand12.grocy.client.ui.DueTone
import io.github.leand12.grocy.client.ui.whenText
import io.github.leand12.grocy.client.resources.ic_error
import io.github.leand12.grocy.client.resources.stock_verify
import io.github.leand12.grocy.client.resources.stock_recheck_yes
import io.github.leand12.grocy.client.resources.today_still_good
import io.github.leand12.grocy.client.resources.lot_tell_opening
import io.github.leand12.grocy.client.resources.lot_event_thaw
import io.github.leand12.grocy.client.resources.lot_event_frozen
import io.github.leand12.grocy.client.resources.lot_event_opened
import io.github.leand12.grocy.client.resources.lot_event_purchased
import io.github.leand12.grocy.client.resources.lot_history
import io.github.leand12.grocy.client.resources.lot_conservation
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.BorderStroke
import io.github.leand12.grocy.client.resources.stock_open_add
import io.github.leand12.grocy.client.resources.stock_open_hours_saved
import io.github.leand12.grocy.client.resources.stock_open_move
import io.github.leand12.grocy.client.resources.stock_open_stay
import io.github.leand12.grocy.client.resources.action_adjust
import io.github.leand12.grocy.client.resources.action_buy
import io.github.leand12.grocy.client.resources.action_buy_amount
import io.github.leand12.grocy.client.resources.buy_pack_other
import io.github.leand12.grocy.client.resources.buy_pack_text
import io.github.leand12.grocy.client.resources.choose_consume_title
import io.github.leand12.grocy.client.resources.choose_lot_text
import io.github.leand12.grocy.client.resources.choose_open_title
import io.github.leand12.grocy.client.resources.choose_spoil_title
import io.github.leand12.grocy.client.resources.action_consume
import io.github.leand12.grocy.client.resources.action_consume_amount
import io.github.leand12.grocy.client.resources.action_finished
import io.github.leand12.grocy.client.resources.action_move
import io.github.leand12.grocy.client.resources.action_on_list
import io.github.leand12.grocy.client.resources.action_open
import io.github.leand12.grocy.client.resources.action_open_amount
import io.github.leand12.grocy.client.resources.action_other
import io.github.leand12.grocy.client.resources.action_purchase_other
import io.github.leand12.grocy.client.resources.action_put_on_list
import io.github.leand12.grocy.client.resources.action_spoil
import io.github.leand12.grocy.client.resources.action_spoil_amount
import io.github.leand12.grocy.client.resources.adjust_field
import io.github.leand12.grocy.client.resources.adjust_closed
import io.github.leand12.grocy.client.resources.adjust_closed_packs
import io.github.leand12.grocy.client.resources.adjust_invalid
import io.github.leand12.grocy.client.resources.adjust_invalid_whole
import io.github.leand12.grocy.client.resources.adjust_opened
import io.github.leand12.grocy.client.resources.adjust_rows_invalid
import io.github.leand12.grocy.client.resources.open_invalid
import io.github.leand12.grocy.client.resources.open_opened
import io.github.leand12.grocy.client.resources.open_text
import io.github.leand12.grocy.client.resources.open_used
import io.github.leand12.grocy.client.resources.amount_invalid
import io.github.leand12.grocy.client.resources.consume_amount_field
import io.github.leand12.grocy.client.resources.consume_amount_text
import io.github.leand12.grocy.client.resources.adjust_lot_text
import io.github.leand12.grocy.client.resources.adjust_presence_text
import io.github.leand12.grocy.client.resources.adjust_text
import io.github.leand12.grocy.client.resources.adjust_title
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.choose
import io.github.leand12.grocy.client.resources.close
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_add_shopping_cart
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_check
import io.github.leand12.grocy.client.resources.ic_chevron_right
import io.github.leand12.grocy.client.resources.ic_close
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_delete
import io.github.leand12.grocy.client.resources.ic_subdirectory_arrow_right
import io.github.leand12.grocy.client.resources.ic_edit
import io.github.leand12.grocy.client.resources.ic_event
import io.github.leand12.grocy.client.resources.ic_expand_less
import io.github.leand12.grocy.client.resources.ic_expand_more
import io.github.leand12.grocy.client.resources.ic_lock_open
import io.github.leand12.grocy.client.resources.ic_production_quantity_limits
import io.github.leand12.grocy.client.resources.ic_sell
import io.github.leand12.grocy.client.resources.ic_storefront
import io.github.leand12.grocy.client.resources.ic_remove
import io.github.leand12.grocy.client.resources.ic_remove_shopping_cart
import io.github.leand12.grocy.client.resources.ic_shopping_cart
import io.github.leand12.grocy.client.resources.ic_notes
import io.github.leand12.grocy.client.resources.ic_swap_horiz
import io.github.leand12.grocy.client.resources.ic_tune
import io.github.leand12.grocy.client.resources.item_quantity
import io.github.leand12.grocy.client.resources.lot_brand
import io.github.leand12.grocy.client.resources.lot_brand_help
import io.github.leand12.grocy.client.resources.lot_edit
import io.github.leand12.grocy.client.resources.lot_edit_history
import io.github.leand12.grocy.client.resources.lot_edit_title
import io.github.leand12.grocy.client.resources.lot_no_date
import io.github.leand12.grocy.client.resources.lot_no_pack
import io.github.leand12.grocy.client.resources.lot_create_store
import io.github.leand12.grocy.client.resources.lot_new_store
import io.github.leand12.grocy.client.resources.lot_new_store_name
import io.github.leand12.grocy.client.resources.lot_note
import io.github.leand12.grocy.client.resources.lot_price
import io.github.leand12.grocy.client.resources.lot_price_field
import io.github.leand12.grocy.client.resources.lot_price_lot
import io.github.leand12.grocy.client.resources.lot_price_pack
import io.github.leand12.grocy.client.resources.lot_price_unit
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
import io.github.leand12.grocy.client.resources.product_keep
import io.github.leand12.grocy.client.resources.product_all_varieties
import io.github.leand12.grocy.client.resources.product_minimum
import io.github.leand12.grocy.client.resources.product_more
import io.github.leand12.grocy.client.resources.product_no_lots
import io.github.leand12.grocy.client.resources.product_none
import io.github.leand12.grocy.client.resources.product_offline
import io.github.leand12.grocy.client.resources.product_choose_variety
import io.github.leand12.grocy.client.resources.product_description
import io.github.leand12.grocy.client.resources.product_family_crumb
import io.github.leand12.grocy.client.resources.product_family_total
import io.github.leand12.grocy.client.resources.purchase_pack
import io.github.leand12.grocy.client.resources.purchase_packs_count
import io.github.leand12.grocy.client.resources.purchase_action
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.client.resources.purchase_place
import io.github.leand12.grocy.client.resources.stock_freeze_confirm
import io.github.leand12.grocy.client.resources.stock_freeze_title
import io.github.leand12.grocy.client.resources.stock_freeze_text
import io.github.leand12.grocy.client.resources.stock_open_hours
import io.github.leand12.grocy.client.resources.stock_thaw_hours
import io.github.leand12.grocy.client.resources.stock_label_instructions
import io.github.leand12.grocy.client.resources.stock_skip_review
import io.github.leand12.grocy.client.resources.stock_storage_no_reminder
import io.github.leand12.grocy.client.resources.purchase_text
import io.github.leand12.grocy.client.resources.purchase_title
import io.github.leand12.grocy.client.resources.put_list_none
import io.github.leand12.grocy.client.resources.put_list_text
import io.github.leand12.grocy.client.resources.put_list_title
import io.github.leand12.grocy.client.resources.save
import io.github.leand12.grocy.client.resources.stock_absent
import io.github.leand12.grocy.client.resources.stock_amount_of
import io.github.leand12.grocy.client.resources.stock_opened
import io.github.leand12.grocy.client.resources.stock_present
import io.github.leand12.grocy.client.resources.variety_unknown
import io.github.leand12.grocy.client.ui.AppMenu
import io.github.leand12.grocy.client.ui.BusyButton
import io.github.leand12.grocy.client.ui.BusyContent
import io.github.leand12.grocy.client.ui.BusyIcon
import io.github.leand12.grocy.client.ui.CheckRow
import io.github.leand12.grocy.client.ui.Detail
import io.github.leand12.grocy.client.ui.Details
import io.github.leand12.grocy.client.ui.Expander
import io.github.leand12.grocy.client.ui.FAB_CLEARANCE
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.MarkdownText
import io.github.leand12.grocy.client.ui.MenuOption
import io.github.leand12.grocy.client.ui.PackLines
import io.github.leand12.grocy.client.ui.PriceBasis
import io.github.leand12.grocy.client.ui.PriceField
import io.github.leand12.grocy.client.ui.ProductThumb
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.Thumb
import io.github.leand12.grocy.client.ui.dateText
import io.github.leand12.grocy.client.ui.display
import io.github.leand12.grocy.client.ui.longDateText
import io.github.leand12.grocy.client.ui.placeIcon
import io.github.leand12.grocy.client.ui.placeName
import io.github.leand12.grocy.client.ui.rememberCloseWhenDone
import io.github.leand12.grocy.client.ui.shapedClickable
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.client.ui.theme.extraColors
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.client.ui.unitLabel
import io.github.leand12.grocy.client.ui.unitPriceText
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
private enum class ProductSheet { Move, Adjust, Other, Purchase, Packs, ConsumeFrom, SpoilFrom, OpenFrom, PutOnList }

/** Os painéis de um lote: as ações dele, e os que essas ações abrem. */
private sealed interface LotSheet {
    val lotId: String

    data class Actions(override val lotId: String) : LotSheet

    data class Move(override val lotId: String) : LotSheet

    data class Adjust(override val lotId: String) : LotSheet

    /** Abrir quanto, num lote sem código (docs/fluxos.md, percurso 3). */
    data class Open(override val lotId: String) : LotSheet

    /** Gastar quanto, num lote sem código fechado (docs/fluxos.md, percurso 4). */
    data class Consume(override val lotId: String) : LotSheet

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
    fab: @Composable () -> Unit,
    inPane: Boolean = false,
    vm: ProductViewModel = koinViewModel(key = route.toString()) { parametersOf(route) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val running by vm.actions.running.collectAsStateWithLifecycle()
    val snackbar = LocalMessages.current.host
    var sheet by remember { mutableStateOf<ProductSheet?>(null) }
    var lotSheet by remember { mutableStateOf<LotSheet?>(route.lotId?.let { LotSheet.Actions(it) }) }
    // Um painel que mandou uma operação fica aberto, com a roda onde se tocou, até ela acabar (docs/fluxos.md, Esperar pela rede).
    val closeWhenDone = rememberCloseWhenDone(vm.actions.busy)
    val closeSheet = { closeWhenDone { sheet = null } }
    StockSnackbars(vm.actions, snackbar)
    // Os nomes das embalagens dos grupos, com o conteúdo só onde for preciso para as distinguir ("Super Bock · 330 ml").
    val labeled = state.lotSections.flatMap { it.groups }.mapNotNull { group -> group.first.label?.let { group.key to it } }
    val groupPacks = labeled.map { it.first }.zip(packTitles(labeled.map { it.second })).toMap()
    // Os grupos abertos.
    var openGroups by remember { mutableStateOf(emptySet<String>()) }
    // Trocar de separador fecha os painéis, que eram do outro produto.
    val select = { id: String ->
        sheet = null
        lotSheet = null
        vm.select(id)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                // Numa família, o título diz o produto aberto e escolhe outro: "Leite › Meio-gordo ▾".
                title = { FamilyTitle(state, select) },
                navigationIcon = {
                    // Ao lado da Despensa, a ficha fecha-se em vez de se voltar atrás.
                    if (inPane) IconAction(Res.drawable.ic_close, Res.string.close, onBack)
                    else IconAction(Res.drawable.ic_arrow_back, Res.string.back, onBack)
                },
                // "Editar" é o do produto do título.
                actions = { IconAction(Res.drawable.ic_edit, Res.string.product_edit, { onEdit(state.id.ifEmpty { route.id }) }) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = fab,
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        if (!state.loaded) return@Scaffold
        ReadableList(Modifier.fillMaxSize().padding(padding), bottom = FAB_CLEARANCE) {
            item { Header(state) }
            item {
                ActionRow(
                    state,
                    running,
                    onAction = { action ->
                        when (action) {
                            ProductAction.Move -> sheet = ProductSheet.Move
                            ProductAction.Purchase -> if (state.choosePack) sheet = ProductSheet.Packs else vm.act(action)
                            ProductAction.Consume -> {
                                val only = state.consumeChoices.singleOrNull()
                                when {
                                    state.chooseConsume -> sheet = ProductSheet.ConsumeFrom
                                    only?.asksAmount == true -> lotSheet = LotSheet.Consume(only.lotId)
                                    else -> vm.act(action)
                                }
                            }
                            ProductAction.Spoil -> if (state.spoilChoices.size > 1) sheet = ProductSheet.SpoilFrom else vm.act(action)
                            ProductAction.Open -> {
                                val only = state.openChoices.singleOrNull()
                                when {
                                    state.chooseOpen -> sheet = ProductSheet.OpenFrom
                                    // Abrir pergunta o que se abriu e o que se gastou logo; por presença, não há o que dizer.
                                    only != null && !state.presence -> lotSheet = LotSheet.Open(only.lotId)
                                    else -> vm.act(action)
                                }
                            }
                            ProductAction.Adjust -> sheet = ProductSheet.Adjust
                            ProductAction.PutOnList -> sheet = ProductSheet.PutOnList
                        }
                    },
                    onOther = { sheet = ProductSheet.Other },
                    onPurchase = { sheet = ProductSheet.Purchase },
                )
            }
            if (!state.online) item { InfoNote(stringResource(Res.string.product_offline), Res.drawable.ic_cloud_off) }
            // Os lotes em grupos do que se distingue na mão, em secções por sítio (docs/fluxos.md, percurso 3). Os títulos dos
            // sítios são os dos lotes; sem lotes, não há título, só a nota, como "Nada planeado para hoje." no "Hoje".
            val sections = state.lotSections
            if (sections.isEmpty()) item { InfoNote(stringResource(Res.string.product_no_lots), Res.drawable.ic_kitchen) }
            sections.forEach { section ->
                item(key = "s-" + section.storage) { PlaceHeader(section, alone = sections.size == 1) }
                section.groups.forEach { group ->
                    // Um grupo de um só lote é o próprio lote: tocar nele abre o painel, como os lotes de um grupo aberto.
                    val single = group.lots.singleOrNull()
                    val open = single == null && group.key in openGroups
                    item(key = group.key) {
                        LotGroupRow(group, groupPacks[group.key], open) {
                            if (single != null) lotSheet = LotSheet.Actions(single.id)
                            else openGroups = if (open) openGroups - group.key else openGroups + group.key
                        }
                    }
                    if (open) {
                        // Tocar num lote mexe só nele: gastar o do Pingo Doce antes do Continente, ou corrigi-lo.
                        items(group.lots, key = { it.id }) { lot -> GroupLotRow(lot) { lotSheet = LotSheet.Actions(lot.id) } }
                    }
                }
            }
            // A descrição fica no fim: é o que se lê de vez em quando ("depois de aberto, no frigorífico"), e no topo
            // afastava as ações e os lotes, que se usam sempre (docs/fluxos.md, percurso 3).
            state.description?.let { description -> item(key = "description") { DescriptionCard(description) } }
        }
    }

    when (sheet) {
        ProductSheet.Move -> {
            val what = state.moving?.let { stringResource(Res.string.stock_amount_of, it.text(), state.name.replaceFirstChar { c -> c.lowercase() }) } ?: state.name
            MoveSheet(what, state.places, running, onDismiss = closeSheet) { storage, confirmed ->
                vm.moveTo(storage, confirmed)
                closeSheet()
            }
        }
        ProductSheet.Adjust -> if (state.presence) {
            PresenceSheet(state.name, running, vm::adjustPresence, onDismiss = closeSheet)
        } else {
            AdjustRowsSheet(state.name, state.adjustRows, state.displayUnit, state.busy, vm::adjustRows, onDismiss = closeSheet)
        }
        ProductSheet.Other -> OtherSheet(state, running, vm, onDismiss = closeSheet)
        ProductSheet.Purchase -> PurchaseSheet(state, vm, onDismiss = closeSheet)
        ProductSheet.Packs -> PackSheet(state, running, onDismiss = closeSheet, onOther = { sheet = ProductSheet.Purchase }) {
            vm.purchasePack(it)
            closeSheet()
        }
        ProductSheet.ConsumeFrom, ProductSheet.SpoilFrom, ProductSheet.OpenFrom -> {
            val (action, title, choices) = when (sheet) {
                ProductSheet.ConsumeFrom -> Triple(ProductAction.Consume, Res.string.choose_consume_title, state.consumeChoices)
                ProductSheet.SpoilFrom -> Triple(ProductAction.Spoil, Res.string.choose_spoil_title, state.spoilChoices)
                else -> Triple(ProductAction.Open, Res.string.choose_open_title, state.openChoices)
            }
            LotChoiceSheet(stringResource(title, state.name), action, choices, running, onDismiss = closeSheet) { lotId ->
                // Abrir pergunta sempre o que se gastou logo; gastar um lote sem código fechado pergunta quanto; deitar fora, não.
                val asks = choices.firstOrNull { it.lotId == lotId }?.asksAmount == true
                when {
                    action == ProductAction.Open -> {
                        sheet = null
                        lotSheet = LotSheet.Open(lotId)
                    }
                    asks && action == ProductAction.Consume -> {
                        sheet = null
                        lotSheet = LotSheet.Consume(lotId)
                    }
                    else -> {
                        vm.actFrom(action, lotId, key = lotId)
                        closeSheet()
                    }
                }
            }
        }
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
        val close = { closeWhenDone { lotSheet = null } }
        when (open) {
            is LotSheet.Actions -> LotActionsSheet(
                state,
                lot,
                running,
                onDismiss = close,
                onAction = {
                    when {
                        it == LotAction.Open && !state.presence -> lotSheet = LotSheet.Open(lot.id)
                        it == LotAction.Consume && lot.asksAmount && !lot.opened -> lotSheet = LotSheet.Consume(lot.id)
                        else -> {
                            vm.actOnLot(lot.id, it)
                            close()
                        }
                    }
                },
                onMove = { lotSheet = LotSheet.Move(lot.id) },
                onAdjust = { lotSheet = LotSheet.Adjust(lot.id) },
                onEdit = { lotSheet = LotSheet.Edit(lot.id) },
            )
            is LotSheet.Move -> {
                val what = lot.amount?.let { stringResource(Res.string.stock_amount_of, it.text(), state.name.replaceFirstChar { c -> c.lowercase() }) } ?: state.name
                MoveSheet(what, state.places.map { it.copy(possible = it.storage != lot.storage) }, running, onDismiss = close) { storage, confirmed ->
                    vm.moveLot(lot.id, storage, confirmed)
                    close()
                }
            }
            is LotSheet.Adjust -> AdjustSheet(
                state.name,
                // Um fechado com código conta-se em embalagens inteiras (docs/stock.md, Lotes abertos).
                current = lot.adjustPack?.let { pack -> lot.qty?.let { Quantity(it.milli * Quantity.ONE.milli / pack.milli) } } ?: lot.inDisplay,
                // Um lote congelado mostra-se, e acerta-se, na unidade base.
                unit = if (lot.frozen) state.baseUnit else state.displayUnit,
                onAdjust = { vm.adjustLot(lot.id, it) },
                onDismiss = close,
                busy = state.busy,
                text = stringResource(Res.string.adjust_lot_text),
                pack = lot.openingAmount.takeIf { lot.adjustPack != null },
                whole = lot.adjustPack != null || lot.wholeUnits,
            )
            is LotSheet.Open -> OpenSheet(
                state.name,
                opens = lot.opens,
                unit = lot.openUnit,
                preview = lot.openingPreview,
                onOpen = { opened, used, hours -> vm.openWith(lot.id, opened, used, hours) },
                onDismiss = close,
                busy = state.busy,
            )
            // Gastar quanto, num lote sem código fechado; na cebola em unidades, começa em 1.
            is LotSheet.Consume -> AmountSheet(
                stringResource(Res.string.choose_consume_title, state.name),
                text = stringResource(Res.string.consume_amount_text),
                label = stringResource(Res.string.consume_amount_field),
                action = stringResource(Res.string.action_consume),
                unit = if (lot.frozen) state.baseUnit else state.displayUnit,
                initial = "1".takeIf { lot.cutsInUnits },
                onDone = { vm.consumeAmount(lot.id, it) },
                onDismiss = close,
                busy = state.busy,
            )
            is LotSheet.Edit -> LotEditSheet(state, lot, onDismiss = close, onCreateStore = vm::createStore) {
                vm.editLot(lot.id, it)
                close()
            }
        }
    }
}

/**
 * O cabeçalho da ficha (docs/fluxos.md, percurso 3): a imagem pequena, à esquerda, e na primeira linha o total,
 * grande, o da família numa variedade ("7,6 L de 10 L de leite") e o mínimo; por baixo, as embalagens, a cinzento,
 * e o que se conta à parte delas.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(state: ProductUi) {
    // Mais espaço em cima: logo por baixo dos separadores, 8 dp colava o cabeçalho a eles.
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        // A imagem da embalagem, inteira (as fotografias das embalagens não se cortam); sem ela, a inicial, como nas listas.
        Thumb(state.imageId, state.name, size = 56.dp, contentScale = ContentScale.Fit, peek = true)
        Column(Modifier.weight(1f)) {
            // As embalagens, como na Despensa (docs/fluxos.md, Em embalagens); uma quantidade só é o próprio total.
            val packs = state.packs?.takeIf { state.inStock }
            // O congelado soma-se no total, como na Despensa: o frio vê-se nas secções por sítio (docs/fluxos.md, percurso 3).
            val headline = when {
                !state.inStock -> stringResource(Res.string.stock_absent)
                state.presence -> stringResource(Res.string.stock_present)
                else -> state.total?.text().orEmpty()
            }
            // O total da família e o mínimo vão na linha do total: por baixo das embalagens, longe dele, perdia-se a que
            // se referiam. Se não couberem, passam para baixo dele.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val big = MaterialTheme.typography.headlineLarge
                // Só com o aberto ("🔓 210 ml"), o total leva o cadeado.
                if (packs != null && packs.isTotal) Box(Modifier.alignByBaseline()) { PackLines(packs, big) }
                else Text(headline, Modifier.alignByBaseline(), style = big)
                // Numa variedade, quanto há na família toda, a seguir ao total, como uma frase: "7,6 L de 10 L de leite".
                val family = state.familyName
                val familyTotal = state.familyTotal
                if (family != null && familyTotal != null) {
                    Text(
                        stringResource(Res.string.product_family_total, familyTotal.text(), family.replaceFirstChar { it.lowercase() }),
                        Modifier.alignByBaseline(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.minimum?.let { Box(Modifier.alignByBaseline().padding(start = 4.dp)) { MinimumTag(it, state.belowMinimum) } }
            }
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                if (packs != null && !packs.isTotal) PackLines(packs, MaterialTheme.typography.bodyLarge)
                // Fora das embalagens, o aberto com o cadeado: "🔓 1 un".
                val details = buildList {
                    state.opened?.let { add(Detail(it.text(), Res.drawable.ic_lock_open)) }
                    if (state.presence && state.keepInStock) add(Detail(stringResource(Res.string.product_keep)))
                }.ifEmpty { listOfNotNull(state.category?.let { Detail(it) }.takeIf { packs == null && state.minimum == null }) }
                if (details.isNotEmpty()) Details(details)
            }
        }
    }
}

/**
 * O mínimo, numa etiqueta ao lado do total, para não se ler como parte dele. Com menos do que o mínimo, fica a
 * amarelo, com o ícone de "Falta em casa", como uma validade a acabar.
 */
@Composable
private fun MinimumTag(minimum: Amount, below: Boolean) {
    val text = stringResource(Res.string.product_minimum, minimum.text())
    if (below) Tag(text, MaterialTheme.extraColors.warnContainer, MaterialTheme.extraColors.onWarnContainer, Res.drawable.ic_production_quantity_limits)
    else Tag(text, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
}

private val VarietyShape = RoundedCornerShape(12.dp)

/**
 * O título da ficha (docs/fluxos.md, percurso 3). Fora de uma família, o nome do produto. Numa família, diz o
 * produto aberto, como o dono e o repositório no GitHub ("Leite ▾" em "Todas", "Leite › Meio-gordo ▾" numa
 * variedade), e tocar nele abre a lista: "Todas" e as variedades, cada uma com o total, e a aberta marcada.
 * Escolher outra volta a montar a ficha, sem navegar.
 */
@Composable
private fun FamilyTitle(state: ProductUi, onSelect: (String) -> Unit) {
    val family = state.familyName
    val top = state.members.firstOrNull()
    if (family == null || top == null) {
        Text(state.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    var open by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Box {
        // A margem por dentro é a de um botão: o fundo do toque não cola ao texto, e a seta fica afastada dele.
        Row(
            Modifier.shapedClickable(VarietyShape) { open = true }.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.id != top.id) Text(stringResource(Res.string.product_family_crumb, family), Modifier.padding(end = 6.dp), color = muted, maxLines = 1)
            Text(if (state.id != top.id) state.name else family, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(
                painterResource(if (open) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more),
                stringResource(Res.string.product_choose_variety),
                Modifier.padding(start = 8.dp),
                tint = muted,
            )
        }
        // Cada uma com a imagem, como nas listas, e o total à direita; a aberta tem o fundo de escolhida.
        AppMenu(open, onDismiss = { open = false }) {
            state.members.forEachIndexed { i, member ->
                val current = member.id == state.id
                MenuOption(
                    if (i == 0) stringResource(Res.string.product_all_varieties) else member.name,
                    onClick = {
                        open = false
                        if (!current) onSelect(member.id)
                    },
                    leading = { ProductThumb(member.id, member.name, size = 32.dp) },
                    trailing = member.total?.text(),
                    selected = current,
                )
            }
        }
    }
}

/**
 * A descrição do produto, numa caixa com o ícone de notas. Com um título como o dos sítios, parecia mais um sítio, por
 * baixo dos lotes.
 */
@Composable
private fun DescriptionCard(description: String) {
    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp).fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(Res.drawable.ic_notes), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(Res.string.product_description),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MarkdownText(description)
    }
}

/**
 * O título de uma secção dos lotes: o sítio, com o ícone dele, e o total. Com um sítio só ([alone]), fica sem o total,
 * que é o do cabeçalho.
 */
@Composable
private fun PlaceHeader(section: LotSection, alone: Boolean) {
    val color = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(painterResource(placeIcon(section.storage)), null, Modifier.size(16.dp), tint = color)
        Text(placeName(section.storage), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = color)
        if (!alone) section.total?.let { Text(it.text(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/**
 * Um grupo de lotes da ficha: o título é a embalagem ([title], de packTitles), ou "Sem embalagem" sem código; por
 * baixo, quanto há, em embalagens, e a variedade; à direita, a validade mais próxima e a seta, que abre os lotes
 * ou, num grupo de um só, o painel dele.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LotGroupRow(group: LotGroup, title: String?, open: Boolean, onClick: () -> Unit) {
    val first = group.first
    val soonest = group.lots.firstOrNull { !it.canUse } ?: group.lots.filter { it.dueDate != null }.minByOrNull { it.dueDate.orEmpty() }
    val details = listOfNotNull(
        lotVariety(first)?.let { Detail(it, Res.drawable.ic_subdirectory_arrow_right) },
        // Nas embalagens, o aberto já tem o cadeado.
        Detail(stringResource(Res.string.stock_opened), Res.drawable.ic_lock_open).takeIf { group.packs == null && group.lots.any { it.opened } },
    )
    ListRow(
        supportingContent = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    group.packs?.let { PackLines(it) } ?: Text(group.amount?.text() ?: stringResource(Res.string.stock_present))
                }
                if (details.isNotEmpty()) Details(details)
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                soonest?.let { StockDueTag(it.dueDate, it.preservation, it.tone) }
                val arrow = when {
                    group.lots.size == 1 -> Res.drawable.ic_chevron_right
                    open -> Res.drawable.ic_expand_less
                    else -> Res.drawable.ic_expand_more
                }
                Icon(painterResource(arrow), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    ) { Text(title ?: stringResource(Res.string.lot_no_pack)) }
}

/** Um lote de um grupo aberto, recuado: quanto tem, em embalagens; por baixo, a data de compra e a loja; a validade à direita. */
@Composable
private fun GroupLotRow(lot: LotLine, onClick: () -> Unit) {
    val details = listOfNotNull(
        lot.purchasedOn?.let { Detail(stringResource(Res.string.lot_purchased, dateText(it)), Res.drawable.ic_event) },
        lot.store?.let { Detail(it, Res.drawable.ic_storefront) },
    )
    ListRow(
        supportingContent = if (details.isEmpty()) null else ({ Details(details) }),
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StockDueTag(lot.dueDate, lot.preservation, lot.tone)
                Icon(painterResource(Res.drawable.ic_chevron_right), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        modifier = Modifier.clickable(onClick = onClick).padding(start = 24.dp),
    ) { lot.packs?.let { PackLines(it) } ?: Text(lotAmount(lot)) }
}

/**
 * As ações da ficha (docs/fluxos.md, percurso 3): as duas primeiras que se podem usar ficam à vista, a
 * primeira em destaque (a última usada); as outras, e as de outra quantidade, ficam em "Mais". Deitar
 * fora vem no fim, a vermelho. Sem rede, só "Pôr na lista" funciona, por isso é a que fica à vista. Enquanto a ação de um
 * botão corre ([running]), a roda fica nele.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionRow(state: ProductUi, running: Any?, onAction: (ProductAction) -> Unit, onOther: () -> Unit, onPurchase: () -> Unit) {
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
            val busy = running == button.action
            if (i == 0) {
                Button({ onAction(button.action) }, enabled = usable(button)) { BusyContent(busy) { ButtonContent(icon, label) } }
            } else {
                FilledTonalButton({ onAction(button.action) }, enabled = usable(button)) { BusyContent(busy) { ButtonContent(icon, label) } }
            }
        }
        Box {
            var open by remember { mutableStateOf(false) }
            OutlinedButton({ open = true }) {
                Text(stringResource(Res.string.product_more))
                Icon(painterResource(Res.drawable.ic_expand_more), null, Modifier.size(18.dp))
            }
            AppMenu(open, onDismiss = { open = false }) {
                val pick = { action: () -> Unit ->
                    open = false
                    action()
                }
                rest.forEach { button ->
                    val (icon, label) = actionContent(button, state)
                    MenuOption(label, { pick { onAction(button.action) } }, icon, enabled = usable(button))
                }
                if (!state.presence) {
                    HorizontalDivider()
                    // Os ícones de gastar e de comprar, como nos botões.
                    MenuOption(
                        stringResource(Res.string.action_other),
                        { pick(onOther) },
                        Res.drawable.ic_remove,
                        enabled = state.online && state.inStock && !state.busy,
                    )
                    // Também sem stock: é assim que entram os legumes da horta.
                    MenuOption(stringResource(Res.string.action_purchase_other), { pick(onPurchase) }, Res.drawable.ic_add, enabled = state.online && !state.busy)
                }
                spoil.forEach { button ->
                    val (icon, label) = actionContent(button, state)
                    HorizontalDivider()
                    MenuOption(label, { pick { onAction(button.action) } }, icon, enabled = usable(button), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** O ícone e o texto de uma ação ("Gastar 1 L"). */
@Composable
private fun actionContent(button: ActionButton, state: ProductUi): Pair<DrawableResource, String> {
    // Quanto mexe e, quando age num lote certo, a embalagem: "Gastar Agros 1 L", "Comprar Mimosa 1 L".
    val amount = listOfNotNull(button.brand, button.amount?.text()).joinToString(" ").ifEmpty { null }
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

/** Mudar [what] ("1 L de leite") para um dos [places]. Enquanto muda ([running] é o sítio), a roda fica na linha dele. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoveSheet(what: String, places: List<Place>, running: Any?, onDismiss: () -> Unit, onPick: (String, Boolean) -> Unit) {
    var freeze by remember { mutableStateOf(false) }
    if (freeze) {
        AlertDialog(
            onDismissRequest = { freeze = false },
            title = { Text(stringResource(Res.string.stock_freeze_title)) },
            text = { Text(stringResource(Res.string.stock_freeze_text)) },
            confirmButton = {
                TextButton({ onPick(Storage.FREEZER, true) }, enabled = running == null) {
                    BusyContent(running == Storage.FREEZER) { Text(stringResource(Res.string.stock_freeze_confirm)) }
                }
            },
            // Quem não confirma não muda o lote: congelado sem confirmar, ficava por verificar e não havia como o confirmar ali.
            dismissButton = { TextButton({ freeze = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(stringResource(Res.string.move_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(Res.string.move_what, what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            places.forEach { place ->
                ListRow(
                    supportingContent = if (place.possible) null else ({ Text(stringResource(Res.string.move_all_here)) }),
                    leadingContent = { if (running == place.storage) BusyIcon() else Icon(painterResource(placeIcon(place.storage)), null) },
                    colors = SheetItemColors,
                    modifier = if (place.possible) Modifier.clickable(enabled = running == null) {
                        // O servidor recusa congelar sem a confirmação: os lotes que mudam vêm todos de fora do Congelador.
                        if (place.storage == Storage.FREEZER) freeze = true else onPick(place.storage, false)
                    } else Modifier,
                ) { Text(placeName(place.storage)) }
            }
        }
    }
}

/** Acertar um produto por presença: diz-se se há, e não o que mudou. [running] é a resposta, enquanto se grava. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PresenceSheet(name: String, running: Any?, onPresence: (Boolean) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(stringResource(Res.string.adjust_title, name), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(Res.string.adjust_presence_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                FilledTonalButton({
                    onPresence(false)
                    onDismiss()
                }, enabled = running == null) { BusyContent(running == false) { Text(stringResource(Res.string.stock_absent)) } }
                Button({
                    onPresence(true)
                    onDismiss()
                }, enabled = running == null) { BusyContent(running == true) { Text(stringResource(Res.string.stock_present)) } }
            }
        }
    }
}

/**
 * Acertar uma quantidade: diz-se quanto há agora, em [unit] ou, com [pack], em embalagens dele; com [whole], só
 * inteiras. [current] começa preenchido; [text] explica o que se acerta. [onAdjust] devolve false se não servir. Enquanto
 * se grava ([busy]), a roda fica no botão.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdjustSheet(
    name: String,
    current: Quantity?,
    unit: UnitDto?,
    onAdjust: (String) -> Boolean,
    onDismiss: () -> Unit,
    busy: Boolean,
    text: String = stringResource(Res.string.adjust_text),
    pack: Amount? = null,
    whole: Boolean = false,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(stringResource(Res.string.adjust_title, name), style = MaterialTheme.typography.headlineSmall)
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            var value by rememberSaveable { mutableStateOf(current?.display().orEmpty()) }
            var invalid by remember { mutableStateOf(false) }
            val go = { if (onAdjust(value)) onDismiss() else invalid = true }
            QuantityField(
                value,
                onChange = {
                    value = it
                    invalid = false
                },
                label = stringResource(if (pack != null) Res.string.purchase_packs_count else Res.string.adjust_field),
                suffix = pack?.let { "× ${it.text()}" } ?: unit?.let { unitLabel(it) },
                invalid = invalid,
                onDone = go,
                modifier = Modifier.fillMaxWidth(),
                error = stringResource(if (whole) Res.string.adjust_invalid_whole else Res.string.adjust_invalid),
            )
            SheetButtons(stringResource(Res.string.action_adjust), onDismiss, go, busy = busy)
        }
    }
}

/**
 * Acertar um produto por quantidade (docs/fluxos.md, percurso 3), com a forma das linhas das embalagens da ficha: uma
 * linha por código, com as embalagens fechadas e o que há aberto, e a dos lotes sem código; ou uma linha só. Cada
 * campo começa no que há agora, e só o que mudar se acerta, num batch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdjustRowsSheet(name: String, rows: List<AdjustRow>, unit: UnitDto?, busy: Boolean, onAdjust: (List<AdjustChange>) -> Boolean, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        // Com várias embalagens, o painel cresce: desliza.
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetColumn {
                Text(stringResource(Res.string.adjust_title, name), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(Res.string.adjust_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                // Dois campos por linha, o fechado e o aberto; o aberto vazio é nada aberto.
                val closed = remember(rows) { rows.map { mutableStateOf(it.closed.display()) } }
                val opened = remember(rows) { rows.map { row -> mutableStateOf(row.opened.takeIf { it > Quantity.ZERO }?.display().orEmpty()) } }
                // Os campos que não servem: o fechado da linha i é 2i, e o aberto 2i + 1.
                var invalid by remember { mutableStateOf(emptySet<Int>()) }
                val unitText = unit?.let { unitLabel(it) }
                val go = {
                    val bad = mutableSetOf<Int>()
                    val changes = rows.mapIndexed { i, row ->
                        val whole = row.pack != null || row.whole
                        val closedValue = parse(closed[i].value.ifBlank { "0" })?.takeIf { it >= Quantity.ZERO && (!whole || it % Quantity.ONE == Quantity.ZERO) }
                        val openedValue = parse(opened[i].value.ifBlank { "0" })?.takeIf { it >= Quantity.ZERO }
                        if (closedValue == null) bad += 2 * i
                        if (openedValue == null) bad += 2 * i + 1
                        AdjustChange(row, closedValue, openedValue)
                    }
                    invalid = when {
                        bad.isNotEmpty() -> bad
                        onAdjust(changes) -> emptySet<Int>().also { onDismiss() }
                        else -> rows.indices.map { 2 * it }.toSet()
                    }
                }
                rows.forEachIndexed { i, row ->
                    if (rows.size > 1) {
                        val title = if (row.loose) stringResource(Res.string.lot_no_pack) else listOfNotNull(row.name, row.pack?.text(), row.variety).joinToString(" · ")
                        Text(title, style = MaterialTheme.typography.labelLarge)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuantityField(
                            closed[i].value,
                            onChange = {
                                closed[i].value = it
                                invalid = invalid - 2 * i
                            },
                            label = stringResource(if (row.pack != null) Res.string.adjust_closed_packs else Res.string.adjust_closed),
                            suffix = row.pack?.let { "× ${it.text()}" } ?: unitText,
                            invalid = 2 * i in invalid,
                            onDone = go,
                            modifier = Modifier.weight(1f),
                        )
                        QuantityField(
                            opened[i].value,
                            onChange = {
                                opened[i].value = it
                                invalid = invalid - (2 * i + 1)
                            },
                            label = stringResource(Res.string.adjust_opened),
                            suffix = unitText,
                            invalid = 2 * i + 1 in invalid,
                            onDone = go,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (invalid.isNotEmpty()) Text(stringResource(Res.string.adjust_rows_invalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                SheetButtons(stringResource(Res.string.action_adjust), onDismiss, go, busy = busy)
            }
        }
    }
}

/**
 * Abrir ou gastar quanto, num lote sem código (docs/fluxos.md, percursos 3 e 4): pode ser um frasco ou muitas
 * courgettes, por isso diz-se quanto, em [unit]. [initial] começa preenchido; [onDone] devolve false se não for uma
 * quantidade.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AmountSheet(
    title: String,
    text: String,
    label: String,
    action: String,
    unit: UnitDto?,
    initial: String?,
    onDone: (String) -> Boolean,
    onDismiss: () -> Unit,
    busy: Boolean,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            var value by rememberSaveable { mutableStateOf(initial.orEmpty()) }
            var invalid by remember { mutableStateOf(false) }
            val go = { if (onDone(value)) onDismiss() else invalid = true }
            QuantityField(
                value,
                onChange = {
                    value = it
                    invalid = false
                },
                label = label,
                suffix = unit?.let { unitLabel(it) },
                invalid = invalid,
                onDone = go,
                modifier = Modifier.fillMaxWidth(),
                error = stringResource(Res.string.amount_invalid),
            )
            SheetButtons(action, onDismiss, go, busy = busy)
        }
    }
}

/**
 * Abrir (docs/fluxos.md, percurso 3): o que se abriu e o que se gastou logo, num batch. Com [opens], abre-se isso, fixo
 * (uma embalagem, 1 un); sem ele, num lote solto ao peso, diz-se quanto, em [unit]. "Gastei" é opcional: vazio, só se
 * abre. [onOpen] devolve false se não servir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpenSheet(
    name: String,
    opens: Amount?,
    unit: UnitDto?,
    preview: OpeningPreview,
    onOpen: (opened: String, used: String, hours: Int?) -> Boolean,
    onDismiss: () -> Unit,
    busy: Boolean,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetColumn {
                Text(stringResource(Res.string.choose_open_title, name), style = MaterialTheme.typography.headlineSmall)
                OpeningRoute(preview)
                Text(stringResource(Res.string.open_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                var hours by rememberSaveable(preview.hours, preview.askHours) { mutableStateOf("") }
                val validHours = hours.isEmpty() || (hours.toIntOrNull() ?: 0) > 0
                var opened by rememberSaveable { mutableStateOf("") }
                var used by rememberSaveable { mutableStateOf("") }
                var invalid by remember { mutableStateOf(false) }
                val go = {
                    if (validHours) {
                        if (onOpen(opened, used, hours.toIntOrNull())) onDismiss() else invalid = true
                    }
                }
                val unitText = unit?.let { unitLabel(it) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (opens != null) {
                        // O que se abre não se escolhe: uma embalagem, ou 1 un.
                        OutlinedTextField(
                            value = opens.value.display(),
                            onValueChange = {},
                            modifier = Modifier.weight(1f),
                            readOnly = true,
                            label = { Text(stringResource(Res.string.open_opened)) },
                            suffix = { Text(unitLabel(opens.unit)) },
                            singleLine = true,
                        )
                    } else {
                        QuantityField(
                            opened,
                            onChange = {
                                opened = it
                                invalid = false
                            },
                            label = stringResource(Res.string.open_opened),
                            suffix = unitText,
                            invalid = invalid,
                            onDone = go,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    QuantityField(
                        used,
                        onChange = {
                            used = it
                            invalid = false
                        },
                        label = stringResource(Res.string.open_used),
                        suffix = unitText,
                        invalid = invalid,
                        onDone = go,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (invalid) Text(stringResource(Res.string.open_invalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                when {
                    preview.hours != null -> Text(stringResource(Res.string.stock_open_hours_saved, durationText(requireNotNull(preview.hours))))
                    preview.askHours -> Expander(stringResource(Res.string.stock_open_add), forceOpen = !validHours) {
                        InstructionHours(stringResource(Res.string.stock_open_hours), hours) { hours = it }
                    }
                }
                SheetButtons(stringResource(Res.string.action_open), onDismiss, go, enabled = validHours, busy = busy)
            }
        }
    }
}

@Composable
private fun OpeningRoute(preview: OpeningPreview) {
    val from = placeName(preview.from)
    val to = placeName(preview.to)
    val route = when {
        from == to -> stringResource(Res.string.stock_open_stay, to)
        else -> stringResource(Res.string.stock_open_move, from, to)
    }
    Text(route, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

/** Um campo de quantidade, com o teclado de números e [suffix] depois do número; com [error], diz porque não serve. */
@Composable
private fun QuantityField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    suffix: String?,
    invalid: Boolean,
    onDone: () -> Unit,
    modifier: Modifier,
    error: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        label = { Text(label) },
        suffix = suffix?.let { { Text(it) } },
        supportingText = if (invalid && error != null) ({ Text(error) }) else null,
        isError = invalid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

/** Cancelar e a ação de um painel, à direita; enquanto a ação corre ([busy]), a roda fica nela. */
@Composable
private fun SheetButtons(action: String, onDismiss: () -> Unit, onAction: () -> Unit, enabled: Boolean = true, busy: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
        BusyButton(onAction, busy, action, enabled = enabled)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun OtherSheet(state: ProductUi, running: Any?, vm: ProductViewModel, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(stringResource(Res.string.other_title, state.name), style = MaterialTheme.typography.headlineSmall)
            // Gastar também tira dos congelados, que já estão no total.
            val has = state.total?.text()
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
            // [running] diz qual dos dois se tocou: true é deitar fora.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton({ go(true) }, enabled = running == null) { BusyContent(running == true) { Text(stringResource(Res.string.action_spoil)) } }
                Button({ go(false) }, enabled = running == null) { BusyContent(running == false) { Text(stringResource(Res.string.action_consume)) } }
            }
        }
    }
}

/**
 * Comprar outra quantidade (docs/fluxos.md, percurso 3), por esta ordem, porque cada um propõe o seguinte: a embalagem
 * (a do código lido, ou a última comprada; "Sem embalagem" é uma quantidade solta), quanto (com uma embalagem, só em
 * embalagens), onde fica (o sítio do código ou do produto) e a data do rótulo. O sítio muda o lembrete da casa, que só
 * conta sem data do rótulo e no tipo de sítio que o perfil recomenda; a data do rótulo só muda quando se escreve.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalTime::class)
@Composable
private fun PurchaseSheet(state: ProductUi, vm: ProductViewModel, onDismiss: () -> Unit) {
    var unitId by rememberSaveable { mutableStateOf(state.displayUnit?.id ?: state.units.firstOrNull()?.id) }
    var value by rememberSaveable { mutableStateOf("") }
    // A embalagem: a do código lido, ou a última comprada; null é "Sem embalagem".
    var packId by rememberSaveable { mutableStateOf(state.scannedPack ?: state.packChoices.firstOrNull()?.barcodeId) }
    val pack = state.packChoices.firstOrNull { it.barcodeId == packId }
    // O sítio proposto: o que o perfil da embalagem, ou do produto, pede.
    val placeFor = { choice: PackChoice? -> choice?.storage ?: state.defaultStorage }
    var storage by rememberSaveable { mutableStateOf(placeFor(pack)) }
    val required = if (pack == null) state.requiredStorage else pack.requiredStorage
    val profile = Profiles.get(if (pack == null) state.profileKey else pack.profileKey)
    val review = (pack?.dueByStorage ?: state.dueByStorage)[storage]
        ?.takeIf { !Storage.unsuitable(storage, required) }
    var label by rememberLabel()
    var picking by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    val go = {
        if (vm.purchaseOther(value, unitId ?: "", label, storage, pack?.barcodeId)) onDismiss() else invalid = true
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetColumn {
                Text(stringResource(Res.string.purchase_title, state.name), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(Res.string.purchase_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (state.packChoices.isNotEmpty()) {
                    // Escolher a embalagem volta a propor o sítio e a validade.
                    val choose = { choice: PackChoice? ->
                        packId = choice?.barcodeId
                        storage = placeFor(choice)
                        invalid = false
                    }
                    Text(stringResource(Res.string.purchase_pack), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.packChoices.forEach { choice ->
                            FilterChip(choice.barcodeId == packId, { choose(choice) }, label = {
                                Text(listOfNotNull(choice.name, choice.pack?.text(), choice.variety).joinToString(" · "))
                            })
                        }
                        FilterChip(pack == null, { choose(null) }, label = { Text(stringResource(Res.string.lot_no_pack)) })
                    }
                }
                // Com uma embalagem, conta-se só em embalagens: "2,5 L de Mimosa" parecia um pacote começado.
                if (pack == null) {
                    Text(stringResource(Res.string.other_unit), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.units.forEach { unit -> FilterChip(unit.id == unitId, { unitId = unit.id }, label = { Text(unitLabel(unit)) }) }
                    }
                }
                val packsTotal = pack?.let { vm.packsTotal(it.barcodeId, value) }
                OutlinedTextField(
                    value = value,
                    onValueChange = {
                        value = it
                        invalid = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(if (pack != null) Res.string.purchase_packs_count else Res.string.item_quantity)) },
                    suffix = if (pack != null) {
                        pack.pack?.let { { Text("× ${it.text()}") } }
                    } else {
                        state.units.firstOrNull { it.id == unitId }?.let { { Text(unitLabel(it)) } }
                    },
                    supportingText = when {
                        invalid -> ({ Text(stringResource(Res.string.other_invalid)) })
                        packsTotal != null -> ({ Text(packsTotal.text()) })
                        else -> null
                    },
                    isError = invalid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (pack != null) KeyboardType.Number else KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { go() }),
                )
                // O sítio antes da validade, porque a validade proposta é a dele.
                Text(stringResource(Res.string.purchase_place), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.places.forEach { place ->
                        FilterChip(
                            place.storage == storage,
                            { storage = place.storage },
                            label = { Text(placeName(place.storage)) },
                            leadingIcon = { Icon(painterResource(placeIcon(place.storage)), null, Modifier.size(18.dp)) },
                        )
                    }
                }
                // Um conselho, e não um erro: a compra faz-se na mesma, mas sem o lembrete do frio recomendado. Mais frio não faz mal.
                if (Storage.unsuitable(storage, required)) {
                    storageHint(required)?.let { Text(it, color = MaterialTheme.extraColors.onWarnContainer) }
                    if ((pack?.dueByStorage ?: state.dueByStorage)[required] != null) {
                        Text(stringResource(Res.string.stock_storage_no_reminder), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                LabelRow(label, ask = profile?.askForLabel == true) { picking = true }
                // O lembrete só conta sem data do rótulo, e "Sem data" também o dispensa.
                if (label == null) review?.let { ReminderRow(it) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
                    BusyButton(go, state.busy, stringResource(Res.string.purchase_action), enabled = value.isNotBlank() && (pack != null || unitId != null))
                }
            }
        }
    }
    if (picking) LabelDialog(label, onDismiss = { picking = false }) { label = it }
}

/**
 * Que embalagem se comprou (docs/fluxos.md, percurso 3): as do produto, a última comprada primeiro, e na ficha
 * de um pai também as das variedades, com o nome delas. Um toque compra; "Outra quantidade" fica no fim. Enquanto
 * compra ([running] é o código), a roda fica no lugar da imagem.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PackSheet(state: ProductUi, running: Any?, onDismiss: () -> Unit, onOther: () -> Unit, onPick: (String) -> Unit) {
    // Abre inteiro, para "Outra quantidade", no fim, ficar à vista.
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetColumn {
                Text(stringResource(Res.string.purchase_title, state.name), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(Res.string.buy_pack_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                val titles = packTitles(state.packChoices.map { it.label })
                state.packChoices.forEachIndexed { i, choice ->
                    // O conteúdo vai por baixo, a não ser que o título já o tenha.
                    val pack = choice.pack.takeIf { titles[i] == choice.name }
                    val details = listOfNotNull(pack?.let { Detail(it.text()) }, choice.variety?.let { Detail(it, Res.drawable.ic_subdirectory_arrow_right) })
                    ListRow(
                        supportingContent = if (details.isEmpty()) null else ({ Details(details) }),
                        leadingContent = { if (running == choice.barcodeId) BusyIcon(40.dp) else Thumb(choice.imageId, choice.name) },
                        colors = SheetItemColors,
                        modifier = Modifier.clickable(enabled = running == null) { onPick(choice.barcodeId) },
                    ) { Text(titles[i]) }
                }
                // Para o que não tem código, ou não é nenhum destes: o ícone fica do tamanho das imagens.
                ListRow(
                    leadingContent = { Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(painterResource(Res.drawable.ic_add), null) } },
                    colors = SheetItemColors,
                    modifier = Modifier.clickable(enabled = running == null, onClick = onOther),
                ) { Text(stringResource(Res.string.buy_pack_other)) }
            }
        }
    }
}

/**
 * Os títulos de embalagens numa lista, só com o que for preciso para as distinguir (docs/fluxos.md, Regras comuns):
 * a marca e a descrição; se outra embalagem ficar com o mesmo título, também o conteúdo ("Super Bock · 330 ml");
 * se ainda assim, o fim do código. Dois grupos da mesma embalagem distinguem-se pelo sítio, e não pelo título.
 */
@Composable
private fun packTitles(labels: List<PackLabel>): List<String> {
    fun clashes(titles: List<String>, i: Int) = labels.indices.any { j -> j != i && titles[j] == titles[i] && labels[j].barcodeId != labels[i].barcodeId }
    val names = labels.map { it.name }
    val withPack = labels.mapIndexed { i, label -> if (clashes(names, i)) listOfNotNull(label.name, label.pack?.text()).joinToString(" · ") else label.name }
    return labels.mapIndexed { i, label ->
        val code = label.code
        if (code != null && clashes(withPack, i)) "${withPack[i]} · …${code.takeLast(4)}" else withPack[i]
    }
}

/**
 * De onde gastar, deitar fora ou abrir (docs/fluxos.md, percurso 3): um grupo por embalagem e sítio, o que expira
 * primeiro em cima. Cada linha é como um lote da ficha, com cada coisa sempre no mesmo sítio: o título é quanto há
 * ("20 × 330 ml"); por baixo, cada detalhe com o seu ícone (a variedade, aberto, o sítio e a embalagem); a validade
 * à direita. Sem secções por variedade, para a ordem ser sempre a da validade. Um toque age no primeiro lote do grupo;
 * enquanto age ([running] é o lote), a roda fica no lugar da validade, porque a linha não tem ícone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LotChoiceSheet(title: String, action: ProductAction, choices: List<LotChoice>, running: Any?, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetColumn {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(Res.string.choose_lot_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                val labeled = choices.mapNotNull { choice -> choice.label?.let { choice.lotId to it } }
                val packNames = labeled.map { it.first }.zip(packTitles(labeled.map { it.second })).toMap()
                val unknown = stringResource(Res.string.variety_unknown)
                choices.forEach { choice ->
                    val variety = choice.variety ?: unknown.takeIf { choice.unknownVariety }
                    val packs = choice.packs
                    // A quantidade no título é a do grupo. Um toque só mexe no primeiro lote.
                    val effect = when (action) {
                        ProductAction.Consume -> choice.moves?.let { stringResource(Res.string.action_consume_amount, it.text()) }
                        ProductAction.Open -> choice.moves?.let { stringResource(Res.string.action_open_amount, it.text()) }
                        ProductAction.Spoil -> choice.spoil?.let { stringResource(Res.string.action_spoil_amount, it.text()) }
                        else -> null
                    }
                    val details = listOfNotNull(
                        effect?.let { Detail(it) },
                        variety?.let { Detail(it, Res.drawable.ic_subdirectory_arrow_right) },
                        // Nas embalagens, o aberto já tem o cadeado no título.
                        if (choice.opened && packs == null) Detail(stringResource(Res.string.stock_opened), Res.drawable.ic_lock_open) else null,
                        Detail(placeName(choice.storage), placeIcon(choice.storage)),
                        packNames[choice.lotId]?.let { Detail(it, Res.drawable.ic_sell) },
                    )
                    ListRow(
                        supportingContent = if (details.isEmpty()) null else ({ Details(details) }),
                        trailingContent = { if (running == choice.lotId) BusyIcon() else StockDueTag(choice.dueDate, choice.preservation, choice.tone) },
                        colors = SheetItemColors,
                        modifier = Modifier.clickable(enabled = running == null) { onPick(choice.lotId) },
                    ) { if (packs != null) PackLines(packs) else Text(choice.amount?.text().orEmpty()) }
                }
            }
        }
    }
}

/**
 * O painel de um lote (docs/fluxos.md, percurso 3, e docs/clientes.md, O painel do lote): o que conta agora, a
 * conservação, o percurso e as ações só sobre ele. Gastar tira o que o botão rápido tiraria; deitar fora e mudar de
 * sítio levam o lote inteiro.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LotActionsSheet(
    state: ProductUi,
    lot: LotLine,
    running: Any?,
    onDismiss: () -> Unit,
    onAction: (LotAction) -> Unit,
    onMove: () -> Unit,
    onAdjust: () -> Unit,
    onEdit: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetColumn {
                // A embalagem do lote, para distinguir a Super Bock mini da de 33 cl.
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Thumb(lot.imageId, lot.variety ?: state.name, size = 64.dp, contentScale = ContentScale.Fit, peek = true)
                    Column {
                        Text(lotVariety(lot) ?: state.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(lotAmount(lot), style = MaterialTheme.typography.headlineSmall)
                    }
                }
                val enabled = state.online && !state.busy
                LotNow(lot, enabled, running, onAction, onMove, onEdit)
                lotConservation(lot).takeIf { it.isNotEmpty() }?.let { facts ->
                    LotBlock(stringResource(Res.string.lot_conservation)) { facts.forEach { LotFactRow(it, lot.tone) } }
                }
                lotHistory(lot, state.dimension).takeIf { it.isNotEmpty() }?.let { steps ->
                    LotBlock(stringResource(Res.string.lot_history)) { LotTimeline(steps) }
                }
                lot.note?.let { Text(it) }
                LotButtons(state, lot, enabled, running, onAction, onMove, onAdjust, onEdit)
                if (!state.online) Text(stringResource(Res.string.lot_offline), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Como se responde ao aviso de um lote, no próprio painel. */
private enum class LotAnswer { Recheck, Move, Opening, Spoil }

/**
 * O que conta agora: aberto e o sítio. Um aviso vai numa caixa com o botão que o resolve, para não se ter de o procurar
 * em "Editar". O prazo fica na linha dele da conservação, para não se repetir.
 */
@Composable
private fun LotNow(lot: LotLine, enabled: Boolean, running: Any?, onAction: (LotAction) -> Unit, onMove: () -> Unit, onEdit: () -> Unit) {
    val issue = lot.preservation?.issue
    val answer = when {
        lot.tone == DueTone.Past || issue == "expired" || issue == "refreeze" -> LotAnswer.Spoil
        lot.recheck != null -> LotAnswer.Recheck
        issue == "unknown_open" -> LotAnswer.Opening
        // A condição só se confirma no sítio que a conservação pede: até lá, a resposta é mudar o lote.
        issue != null -> LotAnswer.Move
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) { Details(lotState(lot)) }
        if (answer != null) LotAlert(lot, answer, enabled, running, onAction, onMove, onEdit)
    }
}

/**
 * O aviso de um lote, com a resposta: o que se passa e o que fazer, sem a data, que está na conservação. Um limite
 * ultrapassado vai a vermelho, o resto com a cor do "Verificar".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LotAlert(lot: LotLine, answer: LotAnswer, enabled: Boolean, running: Any?, onAction: (LotAction) -> Unit, onMove: () -> Unit, onEdit: () -> Unit) {
    val danger = answer == LotAnswer.Spoil
    val container = if (danger) MaterialTheme.colorScheme.errorContainer else MaterialTheme.extraColors.warnContainer
    val content = if (danger) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.extraColors.onWarnContainer
    val status = lotAlertText(lot)
    // "Ainda está bom?" pergunta-se como no "Hoje", com o que se passa por baixo: a condição, ou o lembrete que chegou.
    val title = if (answer == LotAnswer.Recheck) stringResource(Res.string.today_still_good) else status ?: stringResource(Res.string.stock_verify)
    val detail = if (answer == LotAnswer.Recheck) status ?: stringResource(Res.string.lot_review_reached) else null
    val spoil = lot.amount?.let { stringResource(Res.string.action_spoil_amount, it.text()) } ?: stringResource(Res.string.action_spoil)
    val colors = ButtonDefaults.buttonColors(containerColor = content, contentColor = container)
    Column(
        Modifier.fillMaxWidth().background(container, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(Res.drawable.ic_error), null, Modifier.size(20.dp), tint = content)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = content)
                detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = content) }
            }
        }
        FlowRow(Modifier.padding(start = 32.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (answer) {
                LotAnswer.Recheck -> {
                    Button({ onAction(LotAction.Recheck) }, enabled = enabled, colors = colors) {
                        BusyContent(running == LotAction.Recheck) { ButtonContent(Res.drawable.ic_check, stringResource(Res.string.stock_recheck_yes)) }
                    }
                    TextButton({ onAction(LotAction.Spoil) }, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = content)) {
                        BusyContent(running == LotAction.Spoil) { Text(spoil) }
                    }
                }
                LotAnswer.Move -> Button(onMove, enabled = enabled, colors = colors) { ButtonContent(Res.drawable.ic_swap_horiz, stringResource(Res.string.action_move)) }
                LotAnswer.Opening -> Button(onEdit, enabled = enabled, colors = colors) { ButtonContent(Res.drawable.ic_edit, stringResource(Res.string.lot_tell_opening)) }
                LotAnswer.Spoil -> Button({ onAction(LotAction.Spoil) }, enabled = enabled, colors = colors) {
                    BusyContent(running == LotAction.Spoil) { ButtonContent(Res.drawable.ic_delete, spoil) }
                }
            }
        }
    }
}

/** Um bloco do painel do lote, com o título pequeno: "Conservação", "Percurso". */
@Composable
private fun LotBlock(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

/** Uma linha da conservação. A do prazo que conta agora leva a ampulheta e a cor do tom, como as etiquetas da ficha. */
@Composable
private fun LotFactRow(fact: LotFact, tone: DueTone?) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(fact.label, Modifier.width(168.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val color = if (fact.current) dueColor(tone).takeOrElse { LocalContentColor.current } else LocalContentColor.current
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (fact.current) Icon(painterResource(dueIcon(tone)), null, Modifier.padding(top = 2.dp).size(16.dp), tint = color)
            Text(fact.value, style = MaterialTheme.typography.bodyMedium, color = color)
        }
    }
}

/** Um passo do percurso de um lote; [at] ordena-os, um dia ISO ou um instante. */
private class LotStep(val at: String, val title: String, val detail: String? = null)

/**
 * O percurso de um lote, por ordem: a compra, com a loja, o preço e a embalagem, e quando foi aberto, congelado ou tirado
 * do Congelador. Escrevem-se todos igual, "Comprado · 20 dez".
 */
@Composable
private fun lotHistory(lot: LotLine, dimension: String): List<LotStep> {
    val p = lot.preservation
    // "1,99 € por 750 g (2,65 €/kg)": por embalagem, ou pelo que o lote tem, e por kg, litro ou unidade, como nas etiquetas.
    val price = lot.price?.let { price ->
        val money = price.text()
        val basis = lot.priceBasis
        val unit = lot.unitPrice
        when {
            basis == null -> money
            unit == null -> stringResource(Res.string.lot_price, money, basis.text())
            else -> stringResource(Res.string.lot_price_unit, money, basis.text(), unitPriceText(unit, dimension))
        }
    }
    val bought = listOfNotNull(lot.store, price, lot.brand).joinToString(" · ").ifEmpty { null }
    return listOfNotNull(
        lot.purchasedOn?.let { LotStep(it, stringResource(Res.string.lot_event_purchased, dateText(it)), bought) },
        // Sem data de compra (um acerto), a loja e o preço ficam à mesma.
        bought?.takeIf { lot.purchasedOn == null }?.let { LotStep("", it) },
        p?.openedAt?.let { LotStep(it, stringResource(Res.string.lot_event_opened, whenText(it))) },
        p?.frozenAt?.let { LotStep(it, stringResource(Res.string.lot_event_frozen, whenText(it))) },
        p?.thawStartedAt?.let { LotStep(it, stringResource(Res.string.lot_event_thaw, whenText(it))) },
    ).sortedBy { it.at }
}

/** Os passos ligados por uma linha, com o último marcado. */
@Composable
private fun LotTimeline(steps: List<LotStep>) {
    Column {
        steps.forEachIndexed { i, step ->
            val last = i == steps.lastIndex
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.width(12.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val dot = if (last) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    Box(Modifier.padding(top = 6.dp).size(8.dp).background(dot, CircleShape))
                    if (!last) Box(Modifier.padding(top = 4.dp).width(2.dp).weight(1f).background(MaterialTheme.colorScheme.outlineVariant))
                }
                Column(Modifier.padding(bottom = if (last) 0.dp else 12.dp)) {
                    Text(step.title, style = MaterialTheme.typography.bodyMedium)
                    step.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

private enum class LotButtonStyle { Primary, Tonal, Outlined, Danger }

/** [busy]: a ação deste botão está a correr, e a roda fica nele. */
private class LotButtonSpec(val icon: DrawableResource, val label: String, val enabled: Boolean, val style: LotButtonStyle, val busy: Boolean = false, val onClick: () -> Unit)

/**
 * As ações do lote em duas colunas: gastar e abrir em destaque, as outras em contorno, e "Deitar fora" no fim, a vermelho.
 * Este lote foi escolhido à mão, por isso gastar e abrir não dependem da escolha automática.
 */
@Composable
private fun LotButtons(
    state: ProductUi,
    lot: LotLine,
    enabled: Boolean,
    running: Any?,
    onAction: (LotAction) -> Unit,
    onMove: () -> Unit,
    onAdjust: () -> Unit,
    onEdit: () -> Unit,
) {
    val consume = if (state.presence) {
        LotButtonSpec(Res.drawable.ic_remove_shopping_cart, stringResource(Res.string.action_finished), enabled, LotButtonStyle.Primary, running == LotAction.Consume) { onAction(LotAction.Consume) }
    } else {
        // Num lote solto fechado, gastar pergunta quanto, por isso o botão não diz.
        val label = lot.quick?.let { stringResource(Res.string.action_consume_amount, it.text()) } ?: stringResource(Res.string.action_consume)
        val asks = lot.asksAmount && !lot.opened
        LotButtonSpec(Res.drawable.ic_remove, label, enabled && (lot.quick != null || asks), LotButtonStyle.Primary, running == LotAction.Consume) { onAction(LotAction.Consume) }
    }
    // Num lote solto ao peso, abrir pergunta quanto, por isso o botão não diz.
    val open = if (lot.opened) null else {
        val label = lot.opens?.let { stringResource(Res.string.action_open_amount, it.text()) } ?: stringResource(Res.string.action_open)
        LotButtonSpec(Res.drawable.ic_lock_open, label, enabled, LotButtonStyle.Tonal, running == LotAction.Open) { onAction(LotAction.Open) }
    }
    val spoil = lot.amount?.let { stringResource(Res.string.action_spoil_amount, it.text()) } ?: stringResource(Res.string.action_spoil)
    val others = listOfNotNull(
        LotButtonSpec(Res.drawable.ic_swap_horiz, stringResource(Res.string.action_move), enabled, LotButtonStyle.Outlined, onClick = onMove),
        if (state.presence) null else LotButtonSpec(Res.drawable.ic_tune, stringResource(Res.string.action_adjust), enabled, LotButtonStyle.Outlined, onClick = onAdjust),
        LotButtonSpec(Res.drawable.ic_edit, stringResource(Res.string.lot_edit), enabled, LotButtonStyle.Outlined, onClick = onEdit),
        LotButtonSpec(Res.drawable.ic_delete, spoil, enabled, LotButtonStyle.Danger, running == LotAction.Spoil) { onAction(LotAction.Spoil) },
    )
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf(listOfNotNull(consume, open)) + others.chunked(2)).forEachIndexed { i, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { LotPanelButton(it, Modifier.weight(1f)) }
                // Um botão sozinho numa fila de baixo fica na sua coluna; só gastar, sem abrir, ocupa a fila toda.
                if (i > 0 && row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LotPanelButton(spec: LotButtonSpec, modifier: Modifier) {
    val padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    val content: @Composable RowScope.() -> Unit = { BusyContent(spec.busy) { ButtonContent(spec.icon, spec.label) } }
    when (spec.style) {
        LotButtonStyle.Primary -> Button(spec.onClick, modifier, enabled = spec.enabled, contentPadding = padding, content = content)
        LotButtonStyle.Tonal -> FilledTonalButton(spec.onClick, modifier, enabled = spec.enabled, contentPadding = padding, content = content)
        LotButtonStyle.Outlined -> OutlinedButton(spec.onClick, modifier, enabled = spec.enabled, contentPadding = padding, content = content)
        LotButtonStyle.Danger -> OutlinedButton(
            spec.onClick,
            modifier,
            enabled = spec.enabled,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = if (spec.enabled) 0.5f else 0.12f)),
            contentPadding = padding,
            content = content,
        )
    }
}

/**
 * Corrigir um lote (docs/stock.md, Editar um lote): a validade, a data de compra, a loja (ou a origem,
 * "Horta da avó"), a embalagem (o código de barras) e a nota. A quantidade, o sítio e a abertura mudam pelas operações.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LotEditSheet(
    state: ProductUi,
    lot: LotLine,
    onDismiss: () -> Unit,
    onCreateStore: (String, (String) -> Unit) -> Unit,
    onSave: (LotEdit) -> Unit,
) {
    val policy = lot.preservation
    var editedLabel by rememberLabel(lot.id)
    var skipReview by rememberSaveable(lot.id) { mutableStateOf(policy?.dateSkipped == true) }
    val label = editedLabel ?: policy.printedLabel()
    var openHours by rememberSaveable(lot.id) { mutableStateOf(policy?.afterOpenHours?.toString().orEmpty()) }
    var thawHours by rememberSaveable(lot.id) { mutableStateOf(policy?.afterThawHours?.toString().orEmpty()) }
    // A hora de abertura escolhida, num lote aberto sem ela; [openedInvalid] se passava de agora.
    var openedAt by rememberSaveable(lot.id) { mutableStateOf<String?>(null) }
    var openedInvalid by remember { mutableStateOf(false) }
    // O dia da abertura, num lote que só tem um lembrete em dias depois de aberto; [openedOnInvalid] se passava de hoje.
    var openedOn by rememberSaveable(lot.id) { mutableStateOf<String?>(null) }
    var openedOnInvalid by remember { mutableStateOf(false) }
    val editedInstructions = openHours.toIntOrNull() != policy?.afterOpenHours || thawHours.toIntOrNull() != policy?.afterThawHours
    val hoursValid = listOf(openHours, thawHours).all { it.isEmpty() || (it.toIntOrNull() ?: 0) > 0 }
    // Um prazo em horas conta da hora de abertura; sem ele, um lote por abrir sem data ainda pode ter um lembrete em dias.
    val needsTime = lot.opened && policy?.openedAt == null && (openHours.toIntOrNull() ?: 0) > 0
    val needsDay = !needsTime && policy?.issue == "unknown_open"
    var purchased by rememberSaveable(lot.id) { mutableStateOf(lot.purchasedOn) }
    var storeId by rememberSaveable(lot.id) { mutableStateOf(lot.storeId) }
    var productId by rememberSaveable(lot.id) { mutableStateOf(lot.productId) }
    var barcodeId by rememberSaveable(lot.id) { mutableStateOf(lot.barcodeId) }
    var note by rememberSaveable(lot.id) { mutableStateOf(lot.note.orEmpty()) }
    // O nome da loja nova, enquanto se escreve; null sem o campo aberto.
    var newStore by rememberSaveable(lot.id) { mutableStateOf<String?>(null) }
    // O preço escrito; null enquanto não se mexe nele, e então volta como estava guardado.
    var priceText by rememberSaveable(lot.id) { mutableStateOf<String?>(null) }
    // Escrito por kg, litro ou unidade: abre como foi guardado (docs/stock.md, Preços).
    var perUnit by rememberSaveable(lot.id) { mutableStateOf(lot.storedPricePerQty?.let(Quantity::parse) == unitPriceQty(state.dimension)) }
    var priceInvalid by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<LotDate?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetColumn {
                Text(stringResource(Res.string.lot_edit_title, state.name), style = MaterialTheme.typography.headlineSmall)
                LabelRow(label, ask = false) { picking = LotDate.Due }
                policy?.reviewOn?.let { ReminderRow(LocalDate.parse(it)) }
                if (policy?.reviewOn != null || policy?.dateSkipped == true) {
                    CheckRow(stringResource(Res.string.stock_skip_review), skipReview, { skipReview = it })
                }
                // Só se pede o que é preciso para contar (docs/conservacao.md): a hora, para um prazo em horas, e o dia, para
                // um lembrete em dias depois de aberto. Um lote que só vai para o frio não precisa de nada.
                if (needsTime) {
                    OpenedAtRow(openedAt, openedInvalid) { day, hour, minute ->
                        val at = openingInstant(day, hour, minute)
                        openedInvalid = at == null
                        openedAt = at?.toString()
                    }
                } else if (needsDay) {
                    OpenedOnRow(openedOn, openedOnInvalid, policy.openReviewDays) { day ->
                        openedOnInvalid = day > today()
                        openedOn = day.toString().takeUnless { openedOnInvalid }
                    }
                }
                Expander(stringResource(Res.string.stock_label_instructions), forceOpen = !hoursValid, initiallyOpen = policy?.thawStartedAt != null) {
                    LabelInstructionsHelp(policy?.openReviewDays)
                    InstructionHours(stringResource(Res.string.stock_open_hours), openHours) { openHours = it }
                    InstructionHours(stringResource(Res.string.stock_thaw_hours), thawHours) { thawHours = it }
                }
                ListRow(
                    supportingContent = { Text(purchased?.let { longDateText(LocalDate.parse(it)) } ?: stringResource(Res.string.lot_no_date)) },
                    leadingContent = { Icon(painterResource(Res.drawable.ic_event), null) },
                    colors = SheetItemColors,
                    modifier = Modifier.clickable { picking = LotDate.Purchased },
                ) { Text(stringResource(Res.string.lot_purchased_on)) }
                // A loja está sempre à vista, mesmo numa casa sem lojas: a que falta cria-se aqui e fica escolhida
                // (docs/fluxos.md, Criar onde se escolhe).
                Text(stringResource(Res.string.lot_store), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(storeId == null, { storeId = null }, label = { Text(stringResource(Res.string.product_none)) })
                    state.stores.forEach { store -> FilterChip(store.id == storeId, { storeId = store.id }, label = { Text(store.name) }) }
                    if (newStore == null) {
                        AssistChip(
                            { newStore = "" },
                            label = { Text(stringResource(Res.string.lot_new_store)) },
                            enabled = state.online,
                            leadingIcon = { Icon(painterResource(Res.drawable.ic_add), null, Modifier.size(18.dp)) },
                        )
                    }
                }
                newStore?.let { name ->
                    OutlinedTextField(
                        value = name,
                        onValueChange = { newStore = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(Res.string.lot_new_store_name)) },
                        singleLine = true,
                        trailingIcon = {
                            TextButton({
                                onCreateStore(name.trim()) { id ->
                                    storeId = id
                                    newStore = null
                                }
                            }, enabled = name.isNotBlank() && state.online) { Text(stringResource(Res.string.lot_create_store)) }
                        },
                    )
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
                        // Num lote fechado, só as embalagens de que ele tenha embalagens inteiras: a troca não pode deixar um
                        // resto (docs/stock.md, Lotes abertos). Contado à unidade, o pack não conta.
                        fun fits(brand: BrandChoice): Boolean {
                            val pack = (brand.openingQty ?: brand.packQty)?.takeIf { it > Quantity.ZERO } ?: return true
                            val qty = lot.qty ?: return true
                            return lot.opened || lot.wholeUnits || brand.id == lot.barcodeId || qty % pack == Quantity.ZERO
                        }
                        brands.forEach { brand ->
                            val label = labels.getValue(brand.id)
                            val shown = if (labels.values.count { it == label } > 1) "$label · …${brand.code.takeLast(4)}" else label
                            FilterChip(brand.id == barcodeId, { barcodeId = brand.id }, label = { Text(shown) }, enabled = fits(brand))
                        }
                    }
                }
                // O preço é da embalagem escolhida, como na Lista; sem embalagem, do lote como está agora; ou por kg,
                // litro ou unidade. Por presença, como foi pago (docs/stock.md, Preços).
                val pack = brands.firstOrNull { it.id == barcodeId }?.takeIf { it.packQty != null }
                val basis = if (state.presence) null else pack?.packQty ?: lot.qty?.takeIf { it > Quantity.ZERO }
                val priceLabel = when {
                    basis == null -> stringResource(Res.string.lot_price_field)
                    pack != null -> pack.pack?.let { stringResource(Res.string.lot_price_pack, it.text()) } ?: stringResource(Res.string.lot_price_field)
                    else -> lot.amount?.let { stringResource(Res.string.lot_price_lot, it.text()) } ?: stringResource(Res.string.lot_price_field)
                }
                // O guardado, como se mostra agora: escrito igual, volta como estava, sem perder cêntimos a arredondar.
                val storedText = lot.storedPrice?.let { pricePer(it, lot.storedPricePerQty, priceQty(perUnit, basis, state.dimension)).display() }.orEmpty()
                PriceField(
                    text = priceText ?: storedText,
                    onText = {
                        priceText = it
                        priceInvalid = false
                    },
                    perUnit = perUnit,
                    onPerUnit = {
                        // O número fica, e passa a ler-se no outro.
                        priceText = priceText ?: storedText
                        perUnit = it
                    },
                    basis = basis?.let { PriceBasis(it, if (pack != null) pack.pack else lot.amount, isPack = pack != null) },
                    dimension = state.dimension,
                    label = priceLabel,
                    invalid = priceInvalid,
                )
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
                        val text = priceText?.trim()
                        val money = text?.let(::parsePrice)
                        if (!text.isNullOrEmpty() && money == null) {
                            priceInvalid = true
                            return@Button
                        }
                        // Sem mexer no preço, ou escrito como se mostrava, volta como estava guardado; vazio, fica sem preço.
                        val (price, per) = when {
                            text == null || text == storedText -> lot.storedPrice to lot.storedPricePerQty
                            money == null -> null to null
                            else -> money.toString() to priceQty(perUnit, basis, state.dimension)?.toString()
                        }
                        onSave(LotEdit(
                            productId, editedLabel, purchased?.let(LocalDate::parse), storeId, barcodeId, note, price, per,
                            openedAt = openedAt.takeIf { needsTime },
                            openedOn = openedOn.takeIf { needsDay },
                            skipReview = skipReview.takeIf { it != (policy?.dateSkipped == true) },
                            updateInstructions = editedInstructions,
                            afterOpenHours = openHours.toIntOrNull().takeIf { editedInstructions },
                            afterThawHours = thawHours.toIntOrNull().takeIf { editedInstructions },
                        ))
                    }, enabled = state.online && !state.busy && hoursValid) { BusyContent(state.busy) { Text(stringResource(Res.string.save)) } }
                }
            }
        }
    }
    when (picking) {
        LotDate.Due -> LabelDialog(label, onDismiss = { picking = null }) { editedLabel = it }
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
internal fun DateDialog(initial: String?, title: String, clearLabel: String, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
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
        // Desliza numa janela baixa, como um telemóvel deitado: o diálogo encolhe e o calendário não, e os dias da semana
        // ficavam por cima da primeira semana.
        DatePicker(picker, modifier = Modifier.verticalScroll(rememberScrollState()), title = { Text(title, Modifier.padding(start = 24.dp, top = 16.dp)) })
    }
}

/** Escolher a lista onde pôr um produto, sem quantidade (conta como uma embalagem). */
@Composable
internal fun PutOnListSheet(name: String, lists: List<Choice>, onDismiss: () -> Unit, onPick: (String) -> Unit) =
    ListPickerSheet(stringResource(Res.string.put_list_title), stringResource(Res.string.put_list_text, name), lists, onDismiss, onPick = onPick)

/** Escolher uma lista de compras. [pending] é a lista escolhida enquanto se espera pela rede: a roda fica na linha dela. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ListPickerSheet(title: String, text: String, lists: List<Choice>, onDismiss: () -> Unit, pending: String? = null, onPick: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            if (lists.isEmpty()) {
                Text(stringResource(Res.string.put_list_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@SheetColumn
            }
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            lists.forEach { list ->
                ListRow(
                    leadingContent = { if (pending == list.id) BusyIcon() else Icon(painterResource(Res.drawable.ic_shopping_cart), null) },
                    colors = SheetItemColors,
                    modifier = Modifier.clickable(enabled = pending == null) { onPick(list.id) },
                ) { Text(list.name) }
            }
        }
    }
}

/** Dentro de um painel, as linhas ficam sem fundo próprio. */
internal val SheetItemColors: ListItemColors
    @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

/** O estado de um painel em baixo que abre logo inteiro, sem parar a meio. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberFullSheetState(): SheetState =
    rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))

/** O conteúdo de um painel em baixo, com as margens de todos. */
@Composable
internal fun SheetColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

/** Quanto tem um lote: "400 g", ou "Há" num produto que se conta só por haver. */
@Composable
private fun lotAmount(lot: LotLine): String = lot.amount?.text() ?: stringResource(Res.string.stock_present)

/**
 * O estado de um lote: "aberto" e o sítio. Congelado não se escreve, porque é o sítio que o diz
 * (docs/modelo-de-dados.md, Armazenamento).
 */
@Composable
private fun lotState(lot: LotLine): List<Detail> = listOfNotNull(
    Detail(stringResource(Res.string.stock_opened), Res.drawable.ic_lock_open).takeIf { lot.opened },
    Detail(placeName(lot.storage), placeIcon(lot.storage)),
)

/** A variedade de um lote na ficha de um pai: o nome dela, ou "Variedade desconhecida" num lote do próprio pai. */
@Composable
private fun lotVariety(lot: LotLine): String? = lot.variety ?: stringResource(Res.string.variety_unknown).takeIf { lot.unknownVariety }
