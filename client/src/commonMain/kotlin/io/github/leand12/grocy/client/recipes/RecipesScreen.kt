package io.github.leand12.grocy.client.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_menu_book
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
import io.github.leand12.grocy.client.resources.retry
import io.github.leand12.grocy.client.resources.tab_recipes
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.FAB_CLEARANCE
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.MenuActions
import io.github.leand12.grocy.client.ui.MoreMenu
import io.github.leand12.grocy.client.ui.RemoteImage
import io.github.leand12.grocy.client.ui.Tag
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

/**
 * As receitas (docs/fluxos.md, percurso 5), em cartões com a fotografia, o tempo, as porções e o que
 * falta: tocar numa abre-a, com as porções dela.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipesScreen(
    menu: MenuActions,
    onRecipe: (String) -> Unit,
    onNew: () -> Unit,
    fab: @Composable () -> Unit,
    vm: RecipesViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.tab_recipes)) },
                actions = {
                    IconButton(onNew, enabled = state != RecipesUi.Offline) { Icon(painterResource(Res.drawable.ic_add), stringResource(Res.string.recipe_new)) }
                    MoreMenu(menu)
                },
            )
        },
        floatingActionButton = fab,
        snackbarHost = { SnackbarHost(LocalMessages.current.host) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val columns = if (maxWidth < PHONE_WIDTH) GridCells.Fixed(2) else GridCells.Adaptive(240.dp)
            val side = ((maxWidth - GRID_MAX_WIDTH) / 2).coerceAtLeast(0.dp) + 16.dp
            LazyVerticalGrid(
                columns,
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = side, end = side, top = 8.dp, bottom = FAB_CLEARANCE),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (val current = state) {
                    RecipesUi.Loading -> Unit
                    RecipesUi.Offline -> wide {
                        EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.recipes_needs_network_title), stringResource(Res.string.recipes_needs_network_text))
                    }
                    RecipesUi.Failed -> wide {
                        EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.recipes_failed)) {
                            Button(vm::refresh) { Text(stringResource(Res.string.retry)) }
                        }
                    }
                    is RecipesUi.Loaded -> if (current.recipes.isEmpty() && !current.archived) {
                        wide { EmptyState(Res.drawable.ic_menu_book, stringResource(Res.string.recipes_empty_title), stringResource(Res.string.recipes_empty_text)) }
                    } else {
                        wide { Box { FilterChip(current.archived, { vm.showArchived(!current.archived) }, label = { Text(stringResource(Res.string.recipes_archived)) }) } }
                        items(current.recipes, key = { it.id }) { recipe -> RecipeCard(recipe) { onRecipe(recipe.id) } }
                    }
                }
            }
        }
    }
}

/** Um item da grelha com a largura toda: os avisos e o filtro. */
private fun LazyGridScope.wide(content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }) { content() }

/** Uma receita: a fotografia (ou, sem ela, a inicial num fundo de cor), o nome, o tempo, as porções e o que falta. */
@Composable
private fun RecipeCard(recipe: RecipeSummaryDto, onClick: () -> Unit) {
    Card(onClick, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).background(MaterialTheme.colorScheme.tertiaryContainer), contentAlignment = Alignment.Center) {
            val imageId = recipe.imageId
            if (imageId == null) {
                Text(recipe.name.take(1).uppercase(), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
            } else {
                RemoteImage(imageId, Modifier.fillMaxSize(), ContentScale.Crop)
            }
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(recipe.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val details = listOfNotNull(recipe.prepMinutes?.let { stringResource(Res.string.recipe_minutes, it) }, servingsText(Quantity.parse(recipe.servings)))
            Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.padding(top = 4.dp)) {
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
        }
    }
}

/** "1 porção", "4 porções", "2,5 porções": só 1 é singular. */
@Composable
internal fun servingsText(servings: Quantity): String =
    pluralStringResource(Res.plurals.meal_servings, if (servings == Quantity.ONE) 1 else 2, servings.display())
