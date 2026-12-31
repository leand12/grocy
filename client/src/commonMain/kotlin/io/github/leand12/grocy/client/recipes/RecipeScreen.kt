package io.github.leand12.grocy.client.recipes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.data.siteOf
import io.github.leand12.grocy.client.plan.doneText
import io.github.leand12.grocy.client.plan.mealLabel
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.action_adjust
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.cook_again
import io.github.leand12.grocy.client.resources.cook_again_text
import io.github.leand12.grocy.client.resources.cook_again_title
import io.github.leand12.grocy.client.resources.cook_apart
import io.github.leand12.grocy.client.resources.cook_for_meal
import io.github.leand12.grocy.client.resources.cook_which_text
import io.github.leand12.grocy.client.resources.cook_which_title
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_add_shopping_cart
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_check_circle
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_edit
import io.github.leand12.grocy.client.resources.ic_error
import io.github.leand12.grocy.client.resources.ic_event
import io.github.leand12.grocy.client.resources.ic_light_mode
import io.github.leand12.grocy.client.resources.ic_link
import io.github.leand12.grocy.client.resources.ic_remove
import io.github.leand12.grocy.client.resources.ic_skillet
import io.github.leand12.grocy.client.resources.recipe_all
import io.github.leand12.grocy.client.resources.recipe_cook
import io.github.leand12.grocy.client.resources.recipe_cooked_missing_text
import io.github.leand12.grocy.client.resources.recipe_cooked_missing_title
import io.github.leand12.grocy.client.resources.recipe_cooked_ok
import io.github.leand12.grocy.client.resources.recipe_edit
import io.github.leand12.grocy.client.resources.recipe_failed
import io.github.leand12.grocy.client.resources.recipe_fewer
import io.github.leand12.grocy.client.resources.recipe_for
import io.github.leand12.grocy.client.resources.recipe_ingredients
import io.github.leand12.grocy.client.resources.recipe_on_list
import io.github.leand12.grocy.client.resources.recipe_meal_done
import io.github.leand12.grocy.client.resources.recipe_meal_pending
import io.github.leand12.grocy.client.resources.recipe_minutes
import io.github.leand12.grocy.client.resources.recipe_missing_count
import io.github.leand12.grocy.client.resources.recipe_more
import io.github.leand12.grocy.client.resources.recipe_open_source
import io.github.leand12.grocy.client.resources.recipe_qb
import io.github.leand12.grocy.client.resources.recipe_screen_on
import io.github.leand12.grocy.client.resources.recipe_steps
import io.github.leand12.grocy.client.resources.recipe_takes_first
import io.github.leand12.grocy.client.resources.recipe_takes_only
import io.github.leand12.grocy.client.resources.recipe_title
import io.github.leand12.grocy.client.resources.recipe_to_list
import io.github.leand12.grocy.client.resources.recipe_to_list_text
import io.github.leand12.grocy.client.resources.recipe_to_list_title
import io.github.leand12.grocy.client.resources.recipes_needs_network_text
import io.github.leand12.grocy.client.resources.recipes_needs_network_title
import io.github.leand12.grocy.client.resources.retry
import io.github.leand12.grocy.client.resources.rule_check
import io.github.leand12.grocy.client.resources.rule_ignore
import io.github.leand12.grocy.client.resources.rule_presence
import io.github.leand12.grocy.client.resources.status_enough
import io.github.leand12.grocy.client.resources.status_has
import io.github.leand12.grocy.client.resources.status_ignored
import io.github.leand12.grocy.client.resources.status_none
import io.github.leand12.grocy.client.resources.status_only
import io.github.leand12.grocy.client.resources.stock_amount_of
import io.github.leand12.grocy.client.stock.AdjustSheet
import io.github.leand12.grocy.client.stock.ListPickerSheet
import io.github.leand12.grocy.client.stock.StockSnackbars
import io.github.leand12.grocy.client.ui.BusyContent
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.KeepScreenOn
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.MarkdownText
import io.github.leand12.grocy.client.ui.PeekableImage
import io.github.leand12.grocy.client.ui.ProductName
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.RemoteImage
import io.github.leand12.grocy.client.ui.SectionHeader
import io.github.leand12.grocy.client.ui.rememberCloseWhenDone
import io.github.leand12.grocy.client.ui.shapedClickable
import io.github.leand12.grocy.client.ui.text
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Uma receita (docs/fluxos.md, percurso 5): os ingredientes escalados, com o estado de cada um,
 * "Cozinhei" e "Pôr na lista o que falta". Enquanto está aberta, o ecrã não se apaga.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecipeScreen(
    route: RecipeRoute,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    vm: RecipeViewModel = koinViewModel(key = route.toString()) { parametersOf(route) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val cooking by vm.cooking.collectAsStateWithLifecycle()
    val sendingToList by vm.listing.collectAsStateWithLifecycle()
    val snackbar = LocalMessages.current.host
    var adjusting by remember { mutableStateOf<CookedMissing?>(null) }
    var listing by remember { mutableStateOf(false) }
    // A lista escolhida, enquanto se lhe juntam os itens: a roda fica na linha dela.
    var listingTo by remember { mutableStateOf<String?>(null) }
    // As perguntas antes de cozinhar: se é para a refeição de hoje, ou se é para cozinhar outra vez.
    var asking by remember { mutableStateOf<RecipeMeal?>(null) }
    // Na pergunta, qual das respostas se tocou: true é para a refeição.
    var cookingForMeal by remember { mutableStateOf<Boolean?>(null) }
    // Os painéis e as perguntas ficam abertos, com a roda onde se tocou, até o pedido acabar (docs/fluxos.md, Esperar pela rede).
    val closeAdjust = rememberCloseWhenDone(vm.actions.busy)
    val closeListing = rememberCloseWhenDone(vm.listing)
    val closeAsking = rememberCloseWhenDone(vm.cooking)
    StockSnackbars(vm.actions, snackbar, recipes = mapOf(route.id to state.name))
    KeepScreenOn()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.recipe_title)) },
                navigationIcon = { IconAction(Res.drawable.ic_arrow_back, Res.string.back, onBack) },
                actions = {
                    if (state.online && !state.loading) IconAction(Res.drawable.ic_edit, Res.string.recipe_edit, onEdit)
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        ReadableList(Modifier.fillMaxSize().padding(padding)) {
            when {
                !state.online -> item {
                    EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.recipes_needs_network_title), stringResource(Res.string.recipes_needs_network_text))
                }
                state.failed -> item {
                    EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.recipe_failed)) {
                        Button(vm::load) { Text(stringResource(Res.string.retry)) }
                    }
                }
                state.loading -> Unit
                else -> {
                    item { Heading(state, vm) }
                    state.cooked?.let { cooked -> item { Cooked(cooked, onAdjust = { adjusting = it }) } }
                    item {
                        val trailing = when (val missing = state.missing) {
                            null -> null
                            0 -> stringResource(Res.string.recipe_all)
                            else -> pluralStringResource(Res.plurals.recipe_missing_count, missing, missing)
                        }
                        SectionHeader(stringResource(Res.string.recipe_ingredients), trailing)
                    }
                    itemsIndexed(state.ingredients, key = { _, it -> it.id }) { i, ingredient ->
                        Column {
                            // A secção ("Massa", "Molho") aparece antes do primeiro ingrediente dela.
                            val section = ingredient.section
                            if (section != null && section != state.ingredients.getOrNull(i - 1)?.section) {
                                Text(
                                    section,
                                    Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IngredientRow(ingredient, onChoose = { vm.choose(ingredient.productId, it) })
                        }
                    }
                    item {
                        FlowRow(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val meal = state.meal
                            val cook = {
                                when {
                                    meal == null -> vm.cook(forMeal = false)
                                    meal.done == null && meal.fromRoute -> vm.cook(forMeal = true)
                                    else -> asking = meal
                                }
                            }
                            Button(cook, enabled = !state.busy) {
                                BusyContent(cooking) {
                                    Icon(painterResource(Res.drawable.ic_skillet), null, Modifier.size(18.dp))
                                    Spacer(Modifier.size(8.dp))
                                    Text(stringResource(Res.string.recipe_cook))
                                }
                            }
                            if (state.toBuy.isNotEmpty()) {
                                FilledTonalButton({ listing = true }, enabled = !state.busy) {
                                    Icon(painterResource(Res.drawable.ic_add_shopping_cart), null, Modifier.size(18.dp))
                                    Spacer(Modifier.size(8.dp))
                                    Text(stringResource(Res.string.recipe_to_list, state.toBuy.size))
                                }
                            }
                        }
                    }
                    state.meal?.let { meal -> item { MealNote(meal) } }
                    item { InfoNote(stringResource(Res.string.recipe_screen_on), Res.drawable.ic_light_mode) }
                    state.instructions?.takeIf { it.isNotBlank() }?.let { instructions ->
                        item { SectionHeader(stringResource(Res.string.recipe_steps)) }
                        item { MarkdownText(instructions, Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) }
                    }
                }
            }
        }
    }

    adjusting?.let { missing ->
        AdjustSheet(
            missing.name, missing.current, missing.unit,
            onAdjust = { vm.adjust(missing.productId, it) },
            onDismiss = { closeAdjust { adjusting = null } },
            busy = state.busy,
        )
    }
    if (listing) {
        ListPickerSheet(
            stringResource(Res.string.recipe_to_list_title),
            stringResource(Res.string.recipe_to_list_text, state.toBuy.map { (name, amount) ->
                if (amount == null) name else "$name (${amount.text()})"
            }.joinToString(", ")),
            state.lists,
            onDismiss = { closeListing { listing = false } },
            pending = listingTo.takeIf { sendingToList },
        ) {
            listingTo = it
            vm.putOnList(it)
            closeListing { listing = false }
        }
    }
    asking?.let { meal ->
        val label = mealLabel(meal.slot, meal.date)
        val done = meal.done
        val cook = { forMeal: Boolean ->
            cookingForMeal = forMeal
            vm.cook(forMeal)
            closeAsking { asking = null }
        }
        val close = { closeAsking { asking = null } }
        if (done != null) {
            // Já feita: cozinhar outra vez desconta, mas não conta para a refeição.
            AlertDialog(
                onDismissRequest = close,
                title = { Text(stringResource(Res.string.cook_again_title)) },
                text = { Text(stringResource(Res.string.cook_again_text, stringResource(Res.string.recipe_meal_done, label, doneText(done)))) },
                confirmButton = {
                    TextButton({ cook(false) }, enabled = !cooking) { BusyContent(cooking) { Text(stringResource(Res.string.cook_again)) } }
                },
                dismissButton = { TextButton(close, enabled = !cooking) { Text(stringResource(Res.string.cancel)) } },
            )
        } else {
            // Aberta pela lista, mas está no plano de hoje: é para essa refeição?
            AlertDialog(
                onDismissRequest = close,
                title = { Text(stringResource(Res.string.cook_which_title)) },
                text = { Text(stringResource(Res.string.cook_which_text, label)) },
                confirmButton = {
                    TextButton({ cook(true) }, enabled = !cooking) {
                        BusyContent(cooking && cookingForMeal == true) { Text(stringResource(Res.string.cook_for_meal)) }
                    }
                },
                dismissButton = {
                    TextButton({ cook(false) }, enabled = !cooking) {
                        BusyContent(cooking && cookingForMeal == false) { Text(stringResource(Res.string.cook_apart)) }
                    }
                },
            )
        }
    }
}

/** A refeição do plano: quem a fez, ou, aberta a partir dela, que o "Cozinhei" a marca como feita. */
@Composable
private fun MealNote(meal: RecipeMeal) {
    val label = mealLabel(meal.slot, meal.date)
    val done = meal.done
    when {
        done != null -> InfoNote(stringResource(Res.string.recipe_meal_done, label, doneText(done)), Res.drawable.ic_check_circle)
        meal.fromRoute -> InfoNote(stringResource(Res.string.recipe_meal_pending, label), Res.drawable.ic_event)
    }
}

@Composable
private fun Heading(state: RecipeUi, vm: RecipeViewModel) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // A fotografia do prato, cortada a 16:9 e sem ocupar o ecrã todo num ecrã largo.
        state.imageId?.let { imageId ->
            PeekableImage(imageId, state.name) { peek ->
                RemoteImage(
                    imageId,
                    Modifier.widthIn(max = 560.dp).fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest).then(peek),
                    ContentScale.Crop,
                )
            }
        }
        Text(state.name, style = MaterialTheme.typography.headlineSmall)
        val details = listOfNotNull(
            state.prepMinutes?.let { stringResource(Res.string.recipe_minutes, it) },
            state.baseServings?.let { stringResource(Res.string.recipe_for, servingsText(it)) },
        )
        if (details.isNotEmpty()) Text(details.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.sourceUrl?.let { url -> SourceLink(url) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconAction(Res.drawable.ic_remove, Res.string.recipe_fewer, { vm.changeServings(-1) }, outlined = true)
            Text(state.servings?.let { servingsText(it) }.orEmpty(), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium)
            IconAction(Res.drawable.ic_add, Res.string.recipe_more, { vm.changeServings(1) }, outlined = true)
        }
    }
}

/** De onde veio a receita: o site, que abre a receita original no browser. */
@Composable
private fun SourceLink(url: String) {
    val uris = LocalUriHandler.current
    val shape = RoundedCornerShape(8.dp)
    Row(
        // Sem browser para o abrir (raro, no Android), tocar não faz nada.
        Modifier.shapedClickable(shape, onClickLabel = stringResource(Res.string.recipe_open_source)) { runCatching { uris.openUri(url) } }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(painterResource(Res.drawable.ic_link), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Text(siteOf(url), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Um ingrediente. Num genérico (um pai), diz de que variedade vai tirar e deixa escolher outra com stock. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IngredientRow(ingredient: IngredientLine, onChoose: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            ingredient.amount?.text() ?: stringResource(Res.string.recipe_qb),
            Modifier.width(88.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f)) {
            ProductName(ingredient.name, ingredient.family, style = MaterialTheme.typography.bodyLarge)
            val details = listOfNotNull(
                when (ingredient.rule) {
                    RuleNote.Check -> stringResource(Res.string.rule_check)
                    RuleNote.Ignore -> stringResource(Res.string.rule_ignore)
                    RuleNote.Presence -> stringResource(Res.string.rule_presence)
                    null -> null
                },
                ingredient.note,
                ingredient.lists.takeIf { it.isNotEmpty() }?.let { pluralStringResource(Res.plurals.recipe_on_list, it.size, it.joinToString(", ")) },
            )
            if (details.isNotEmpty()) {
                Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (ingredient.varieties.isNotEmpty()) {
                val from = ingredient.varieties.firstOrNull { it.productId == ingredient.chosen } ?: ingredient.varieties.first()
                val text = if (ingredient.chosen == null) Res.string.recipe_takes_first else Res.string.recipe_takes_only
                Text(stringResource(text, from.name), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (ingredient.varieties.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ingredient.varieties.forEach { variety ->
                        val label = listOfNotNull(variety.name, variety.amount?.text()).joinToString(" · ")
                        FilterChip(variety.productId == ingredient.chosen, { onChoose(variety.productId) }, label = { Text(label) })
                    }
                }
            }
        }
        ingredient.status?.let { Status(it) }
    }
}

@Composable
private fun Status(status: IngredientStatus) {
    val (icon, text, color) = when (status) {
        IngredientStatus.Enough -> Triple(Res.drawable.ic_check_circle, stringResource(Res.string.status_enough), MaterialTheme.colorScheme.primary)
        IngredientStatus.Has -> Triple(Res.drawable.ic_check_circle, stringResource(Res.string.status_has), MaterialTheme.colorScheme.primary)
        IngredientStatus.None -> Triple(Res.drawable.ic_error, stringResource(Res.string.status_none), MaterialTheme.colorScheme.error)
        is IngredientStatus.Only -> Triple(Res.drawable.ic_error, stringResource(Res.string.status_only, status.amount?.text().orEmpty()), MaterialTheme.colorScheme.error)
        IngredientStatus.Ignored -> Triple(Res.drawable.ic_remove, stringResource(Res.string.status_ignored), MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = color)
        Spacer(Modifier.size(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Depois de cozinhar: o stock tinha tudo, ou o que dizia que não havia, com "Acertar" (docs/fluxos.md, percurso 5). */
@Composable
private fun Cooked(cooked: List<CookedMissing>, onAdjust: (CookedMissing) -> Unit) {
    if (cooked.isEmpty()) {
        InfoNote(stringResource(Res.string.recipe_cooked_ok), Res.drawable.ic_check_circle)
        return
    }
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(Res.string.recipe_cooked_missing_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(Res.string.recipe_cooked_missing_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            cooked.forEach { missing ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val name = missing.name.replaceFirstChar { it.lowercase() }
                    val text = missing.missing?.let { stringResource(Res.string.stock_amount_of, it.text(), name) } ?: name
                    Text(text, Modifier.weight(1f))
                    TextButton({ onAdjust(missing) }) { Text(stringResource(Res.string.action_adjust)) }
                }
            }
        }
    }
}
