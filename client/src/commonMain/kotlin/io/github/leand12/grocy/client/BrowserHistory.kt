package io.github.leand12.grocy.client

import androidx.compose.runtime.Composable
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import io.github.leand12.grocy.client.catalog.CatalogRoute
import io.github.leand12.grocy.client.catalog.ProductEditRoute
import io.github.leand12.grocy.client.plan.RotationRoute
import io.github.leand12.grocy.client.plan.RotationsRoute
import io.github.leand12.grocy.client.recipes.RecipeEditRoute
import io.github.leand12.grocy.client.recipes.RecipeRoute
import io.github.leand12.grocy.client.stock.ProductRoute

/** Na web, os botões "Para trás" e "Para a frente" do browser andam pelos ecrãs da app. No Android não faz nada. */
@Composable
expect fun BrowserHistory(navController: NavHostController)

/** O endereço de cada ecrã na barra do browser ("#despensa"). */
internal fun webPath(entry: NavBackStackEntry): String {
    val destination = entry.destination
    val name = listOf(
        TodayRoute::class to "hoje",
        PantryRoute::class to "despensa",
        ListRoute::class to "lista",
        ArrivalRoute::class to "o-que-entrou",
        PlanRoute::class to "plano",
        RotationsRoute::class to "rotacoes",
        RotationRoute::class to "rotacao",
        RecipesRoute::class to "receitas",
        RecipeRoute::class to "receita",
        RecipeEditRoute::class to "receita-editar",
        ProductRoute::class to "produto",
        CatalogRoute::class to "catalogo",
        ProductEditRoute::class to "catalogo-produto",
        HistoryRoute::class to "historico",
        SettingsRoute::class to "definicoes",
    ).firstOrNull { (route, _) -> destination.hasRoute(route) }?.second ?: "hoje"
    return "#$name"
}
