package io.github.leand12.grocy.client

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_calendar_month
import io.github.leand12.grocy.client.resources.ic_menu_book
import io.github.leand12.grocy.client.resources.ic_today
import io.github.leand12.grocy.client.resources.plan_empty
import io.github.leand12.grocy.client.resources.recipes_empty
import io.github.leand12.grocy.client.resources.today_empty
import io.github.leand12.grocy.client.list.ListScreen
import io.github.leand12.grocy.client.putaway.ArrivalScreen
import io.github.leand12.grocy.client.settings.SettingsScreen
import io.github.leand12.grocy.client.stock.HistoryScreen
import io.github.leand12.grocy.client.stock.PantryScreen
import io.github.leand12.grocy.client.stock.ProductRoute
import io.github.leand12.grocy.client.stock.ProductScreen
import io.github.leand12.grocy.client.ui.EmptyScreen
import io.github.leand12.grocy.client.ui.MenuActions
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** A app, depois de entrar: os cinco separadores e a navegação entre eles, iguais no Android e na web. */
@Composable
fun App() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    // Cada ecrã desenha a sua barra de topo, que já trata da barra de estado.
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { tab ->
                    val selected = backStackEntry?.destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(tab.route) {
                                // Voltar a um separador repõe onde se estava nele.
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(painterResource(if (selected) tab.selectedIcon else tab.icon), contentDescription = null) },
                        label = { Text(stringResource(tab.label)) },
                    )
                }
            }
        },
    ) { padding ->
        val menu = MenuActions(
            onHistory = { navController.navigate(HistoryRoute) { launchSingleTop = true } },
            onSettings = { navController.navigate(SettingsRoute) { launchSingleTop = true } },
        )
        val back: () -> Unit = { navController.popBackStack() }
        val product = { id: String -> navController.navigate(ProductRoute(id)) }
        NavHost(navController, startDestination = TodayRoute, modifier = Modifier.padding(padding)) {
            composable<TodayRoute> { EmptyScreen(Tab.Today, Res.string.today_empty, Res.drawable.ic_today, menu) }
            composable<PantryRoute> { PantryScreen(menu, onProduct = product, fab = {}) }
            composable<ListRoute> { ListScreen(menu, onArrived = { navController.navigate(ArrivalRoute) }) }
            composable<ArrivalRoute> { ArrivalScreen(onBack = back) }
            composable<PlanRoute> { EmptyScreen(Tab.Plan, Res.string.plan_empty, Res.drawable.ic_calendar_month, menu) }
            composable<RecipesRoute> { EmptyScreen(Tab.Recipes, Res.string.recipes_empty, Res.drawable.ic_menu_book, menu) }
            composable<ProductRoute> { entry -> ProductScreen(entry.toRoute<ProductRoute>(), onBack = back) }
            composable<HistoryRoute> { HistoryScreen(onBack = back) }
            composable<SettingsRoute> { SettingsScreen(onBack = back) }
        }
    }
}
