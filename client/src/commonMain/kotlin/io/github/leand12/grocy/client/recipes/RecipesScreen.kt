package io.github.leand12.grocy.client.recipes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.data.QUICK_MINUTES
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_grid_view
import io.github.leand12.grocy.client.resources.ic_menu_book
import io.github.leand12.grocy.client.resources.ic_search
import io.github.leand12.grocy.client.resources.ic_view_list
import io.github.leand12.grocy.client.resources.list_no_category
import io.github.leand12.grocy.client.resources.meal_servings
import io.github.leand12.grocy.client.resources.recipe_all
import io.github.leand12.grocy.client.resources.recipe_archived_tag
import io.github.leand12.grocy.client.resources.recipe_minutes
import io.github.leand12.grocy.client.resources.recipe_missing
import io.github.leand12.grocy.client.resources.recipe_new
import io.github.leand12.grocy.client.resources.recipes_archived
import io.github.leand12.grocy.client.resources.recipes_empty_text
import io.github.leand12.grocy.client.resources.recipes_empty_title
import io.github.leand12.grocy.client.resources.recipes_failed
import io.github.leand12.grocy.client.resources.recipes_needs_network_text
import io.github.leand12.grocy.client.resources.recipes_needs_network_title
import io.github.leand12.grocy.client.resources.recipes_nothing
import io.github.leand12.grocy.client.resources.recipes_quick
import io.github.leand12.grocy.client.resources.recipes_ready
import io.github.leand12.grocy.client.resources.recipes_search
import io.github.leand12.grocy.client.resources.recipes_view_grid
import io.github.leand12.grocy.client.resources.recipes_view_list
import io.github.leand12.grocy.client.resources.retry
import io.github.leand12.grocy.client.resources.tab_recipes
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.FAB_CLEARANCE
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalHasSidebar
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.MenuActions
import io.github.leand12.grocy.client.ui.MoreMenu
import io.github.leand12.grocy.client.ui.PullRefreshBox
import io.github.leand12.grocy.client.ui.READABLE_WIDTH
import io.github.leand12.grocy.client.ui.RemoteImage
import io.github.leand12.grocy.client.ui.SectionHeader
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.ToggleChip
import io.github.leand12.grocy.client.ui.WhileVisible
import io.github.leand12.grocy.client.ui.display
import io.github.leand12.grocy.client.ui.theme.extraColors
import io.github.leand12.grocy.recipes.RecipeSummaryDto
import io.github.leand12.grocy.units.Quantity
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Abaixo desta largura (o telemóvel), duas colunas de cartões; acima, tantas quantas couberem. */
private val PHONE_WIDTH = 600.dp

/** A largura máxima da grelha: num ecrã muito largo, os cartões não se espalham até às bordas. */
private val GRID_MAX_WIDTH = 1200.dp

/** A margem da grelha até aos cartões. */
private val GRID_GUTTER = 16.dp

/** A margem do texto dentro de um cartão: os cabeçalhos das secções alinham com ela. */
private val CARD_PADDING = 12.dp

/** A fotografia de uma receita na vista em lista. */
private val ROW_THUMB = 56.dp

/**
 * As receitas (docs/fluxos.md, percurso 5): a pesquisa, os filtros e as receitas por categoria, em cartões com a
 * fotografia ou em linhas, como se escolher no topo. Tocar numa abre-a, com as porções dela.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RecipesScreen(
    menu: MenuActions,
    onRecipe: (String) -> Unit,
    onNew: () -> Unit,
    fab: @Composable () -> Unit,
    vm: RecipesViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    WhileVisible(vm) { vm.watchRecipes() }
    val grid = view == RecipeView.Grid
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.tab_recipes)) },
                actions = {
                    // O botão mostra a vista para onde muda.
                    if (grid) {
                        IconAction(Res.drawable.ic_view_list, Res.string.recipes_view_list, vm::toggleView)
                    } else {
                        IconAction(Res.drawable.ic_grid_view, Res.string.recipes_view_grid, vm::toggleView)
                    }
                    IconAction(Res.drawable.ic_add, Res.string.recipe_new, onNew, enabled = state != RecipesUi.Offline)
                    MoreMenu(menu)
                },
            )
        },
        floatingActionButton = fab,
        snackbarHost = { SnackbarHost(LocalMessages.current.host) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        PullRefreshBox(vm.pullRefresh, Modifier.fillMaxSize().padding(padding)) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // Uma grelha de uma coluna, na lista: as secções e os filtros são os mesmos nas duas vistas.
                val columns = when {
                    !grid -> GridCells.Fixed(1)
                    maxWidth < PHONE_WIDTH -> GridCells.Fixed(2)
                    else -> GridCells.Adaptive(240.dp)
                }
                val side = if (grid) ((maxWidth - GRID_MAX_WIDTH) / 2).coerceAtLeast(0.dp) + GRID_GUTTER else ((maxWidth - READABLE_WIDTH) / 2).coerceAtLeast(0.dp)
                // Na lista, as linhas já têm a margem delas; na grelha, a margem é a da grelha.
                val inset = if (grid) 0.dp else 16.dp
                LazyVerticalGrid(
                    columns,
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = side, end = side, top = 8.dp, bottom = FAB_CLEARANCE),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(if (grid) 12.dp else 0.dp),
                ) {
                    when (val current = state) {
                        RecipesUi.Loading -> Unit
                        RecipesUi.Offline -> wide {
                            EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.recipes_needs_network_title), stringResource(Res.string.recipes_needs_network_text))
                        }
                        RecipesUi.Failed -> wide {
                            EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.recipes_failed)) {
                                Button(vm::retry) { Text(stringResource(Res.string.retry)) }
                            }
                        }
                        is RecipesUi.Loaded -> if (current.empty) {
                            wide { EmptyState(Res.drawable.ic_menu_book, stringResource(Res.string.recipes_empty_title), stringResource(Res.string.recipes_empty_text)) }
                        } else {
                            wide { SearchField(current.filter.query, vm::setQuery, inset) }
                            wide { Filters(current, vm, inset) }
                            if (current.sections.isEmpty()) {
                                wide {
                                    Text(
                                        stringResource(Res.string.recipes_nothing),
                                        Modifier.padding(32.dp),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            for (section in current.sections) {
                                // Por categoria, como a Despensa: o cabeçalho fica fixo ao deslizar.
                                if (section.titled) {
                                    stickyHeader(key = "s-" + section.category?.id) {
                                        Surface(color = MaterialTheme.colorScheme.surface) {
                                            SectionHeader(section.category?.name ?: stringResource(Res.string.list_no_category), inset = if (grid) CARD_PADDING else 16.dp)
                                        }
                                    }
                                }
                                items(section.recipes, key = { it.id }) { recipe ->
                                    if (grid) RecipeCard(recipe) { onRecipe(recipe.id) } else RecipeRow(recipe) { onRecipe(recipe.id) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Um item da grelha com a largura toda: os avisos, a pesquisa e os filtros. */
private fun LazyGridScope.wide(content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, inset: Dp) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = inset, vertical = 8.dp),
        placeholder = { Text(stringResource(Res.string.recipes_search)) },
        leadingIcon = { Icon(painterResource(Res.drawable.ic_search), null) },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    )
}

/** Os filtros, cada um no seu chip, como na Despensa: numa linha que desliza no telemóvel, e que passa para baixo com a barra lateral. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(state: RecipesUi.Loaded, vm: RecipesViewModel, inset: Dp) {
    val chips = @Composable {
        ToggleChip(state.filter.ready, vm::toggleReady, stringResource(Res.string.recipes_ready))
        ToggleChip(state.filter.quick, vm::toggleQuick, stringResource(Res.string.recipes_quick, QUICK_MINUTES))
        ToggleChip(state.archived, { vm.showArchived(!state.archived) }, stringResource(Res.string.recipes_archived))
    }
    if (LocalHasSidebar.current) {
        FlowRow(Modifier.padding(horizontal = inset), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    } else {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = inset), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    }
}

/** Uma receita em cartão: a fotografia (ou, sem ela, a inicial num fundo de cor), o nome, o tempo, as porções e o que falta. */
@Composable
private fun RecipeCard(recipe: RecipeSummaryDto, onClick: () -> Unit) {
    Card(onClick, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        RecipePhoto(recipe, Modifier.fillMaxWidth().aspectRatio(16f / 10f), large = true)
        Column(Modifier.padding(CARD_PADDING), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(recipe.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(details(recipe), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.padding(top = 4.dp)) { RecipeTag(recipe) }
        }
    }
}

/** Uma receita em linha: a fotografia pequena, o nome, o tempo e as porções e, à direita, o que falta. */
@Composable
private fun RecipeRow(recipe: RecipeSummaryDto, onClick: () -> Unit) {
    ListRow(
        leadingContent = { RecipePhoto(recipe, Modifier.size(ROW_THUMB).clip(RoundedCornerShape(12.dp)), large = false) },
        supportingContent = { Text(details(recipe)) },
        trailingContent = { RecipeTag(recipe) },
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(recipe.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A fotografia da receita ou, sem ela, a inicial num fundo de cor. */
@Composable
private fun RecipePhoto(recipe: RecipeSummaryDto, modifier: Modifier, large: Boolean) {
    Box(modifier.background(MaterialTheme.colorScheme.tertiaryContainer), contentAlignment = Alignment.Center) {
        val imageId = recipe.imageId
        if (imageId == null) {
            Text(
                recipe.name.take(1).uppercase(),
                style = if (large) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        } else {
            RemoteImage(imageId, Modifier.fillMaxSize(), ContentScale.Crop)
        }
    }
}

/** "20 min · 4 porções". */
@Composable
private fun details(recipe: RecipeSummaryDto): String =
    listOfNotNull(recipe.prepMinutes?.let { stringResource(Res.string.recipe_minutes, it) }, servingsText(Quantity.parse(recipe.servings))).joinToString(" · ")

/** "arquivada", "tens tudo" ou "faltam 2". */
@Composable
private fun RecipeTag(recipe: RecipeSummaryDto) {
    when {
        recipe.archived -> Tag(stringResource(Res.string.recipe_archived_tag), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        recipe.missing == 0 -> Tag(stringResource(Res.string.recipe_all), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        else -> Tag(
            pluralStringResource(Res.plurals.recipe_missing, recipe.missing, recipe.missing),
            MaterialTheme.extraColors.warnContainer,
            MaterialTheme.extraColors.onWarnContainer,
        )
    }
}

/** "1 porção", "4 porções", "2,5 porções": só 1 é singular. */
@Composable
internal fun servingsText(servings: Quantity): String =
    pluralStringResource(Res.plurals.meal_servings, if (servings == Quantity.ONE) 1 else 2, servings.display())
