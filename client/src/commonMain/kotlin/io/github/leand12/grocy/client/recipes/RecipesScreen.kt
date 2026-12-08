package io.github.leand12.grocy.client.recipes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import io.github.leand12.grocy.client.ui.MenuActions
import io.github.leand12.grocy.client.ui.MoreMenu
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.Thumb
import io.github.leand12.grocy.client.ui.display
import io.github.leand12.grocy.recipes.RecipeSummaryDto
import io.github.leand12.grocy.units.Quantity
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** As receitas (docs/fluxos.md, percurso 5): tocar numa abre-a, com as porções dela. */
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
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            when (val current = state) {
                RecipesUi.Loading -> Unit
                RecipesUi.Offline -> item {
                    EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.recipes_needs_network_title), stringResource(Res.string.recipes_needs_network_text))
                }
                RecipesUi.Failed -> item {
                    EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.recipes_failed)) {
                        Button(vm::refresh) { Text(stringResource(Res.string.retry)) }
                    }
                }
                is RecipesUi.Loaded -> if (current.recipes.isEmpty() && !current.archived) {
                    item { EmptyState(Res.drawable.ic_menu_book, stringResource(Res.string.recipes_empty_title), stringResource(Res.string.recipes_empty_text)) }
                } else {
                    item {
                        FilterChip(current.archived, { vm.showArchived(!current.archived) }, label = { Text(stringResource(Res.string.recipes_archived)) }, Modifier.padding(horizontal = 16.dp))
                    }
                    items(current.recipes, key = { it.id }) { recipe -> RecipeLine(recipe) { onRecipe(recipe.id) } }
                }
            }
        }
    }
}

@Composable
private fun RecipeLine(recipe: RecipeSummaryDto, onClick: () -> Unit) {
    val details = listOfNotNull(recipe.prepMinutes?.let { stringResource(Res.string.recipe_minutes, it) }, servingsText(Quantity.parse(recipe.servings)))
    ListItem(
        headlineContent = { Text(recipe.name) },
        leadingContent = { Thumb(recipe.imageId, recipe.name) },
        supportingContent = { Text(details.joinToString(" · ")) },
        trailingContent = {
            if (recipe.archived) {
                Tag(stringResource(Res.string.recipe_archived_tag), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (recipe.missing == 0) {
                Tag(stringResource(Res.string.recipe_all), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
            } else {
                Tag(pluralStringResource(Res.plurals.recipe_missing, recipe.missing, recipe.missing), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** "1 porção", "4 porções", "2,5 porções": só 1 é singular. */
@Composable
internal fun servingsText(servings: Quantity): String =
    pluralStringResource(Res.plurals.meal_servings, if (servings == Quantity.ONE) 1 else 2, servings.display())
