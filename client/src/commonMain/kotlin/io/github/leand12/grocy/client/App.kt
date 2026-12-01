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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.leand12.grocy.client.list.ListScreen
import io.github.leand12.grocy.client.plan.PlanScreen
import io.github.leand12.grocy.client.plan.RotationRoute
import io.github.leand12.grocy.client.plan.RotationScreen
import io.github.leand12.grocy.client.plan.RotationsRoute
import io.github.leand12.grocy.client.plan.RotationsScreen
import io.github.leand12.grocy.client.putaway.ArrivalScreen
import io.github.leand12.grocy.client.recipes.RecipeRoute
import io.github.leand12.grocy.client.recipes.RecipeScreen
import io.github.leand12.grocy.client.recipes.RecipesScreen
import io.github.leand12.grocy.client.scan.HomeScan
import io.github.leand12.grocy.client.scan.ScanFab
import io.github.leand12.grocy.client.settings.SettingsScreen
import io.github.leand12.grocy.client.stock.HistoryScreen
import io.github.leand12.grocy.client.stock.PantryScreen
import io.github.leand12.grocy.client.stock.ProductRoute
import io.github.leand12.grocy.client.stock.ProductScreen
import io.github.leand12.grocy.client.today.TodayScreen
import io.github.leand12.grocy.client.ui.MenuActions
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** A app, depois de entrar: os cinco separadores e a navegação entre eles, iguais no Android e na web. */
@Composable
fun App() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    var scanning by remember { mutableStateOf(false) }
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
        // O botão de ler códigos aparece em todos os ecrãs do Android; a Lista tem o seu, que risca.
        val fab = @Composable { ScanFab { scanning = true } }
        NavHost(navController, startDestination = TodayRoute, modifier = Modifier.padding(padding)) {
            composable<TodayRoute> { TodayScreen(menu, onProduct = product, onRecipe = { id, servings -> navController.navigate(RecipeRoute(id, servings)) }, fab = fab) }
            composable<PantryRoute> { PantryScreen(menu, onProduct = product, fab = fab) }
            composable<ListRoute> { ListScreen(menu, onArrived = { navController.navigate(ArrivalRoute) }) }
            composable<ArrivalRoute> { ArrivalScreen(onBack = back) }
            composable<PlanRoute> {
                PlanScreen(
                    menu,
                    onRecipe = { id, servings -> navController.navigate(RecipeRoute(id, servings)) },
                    onRotations = { navController.navigate(RotationsRoute) },
                    onRotation = { navController.navigate(it) },
                    fab = fab,
                )
            }
            composable<RotationsRoute> { RotationsScreen(onBack = back, onRotation = { navController.navigate(it) }) }
            composable<RotationRoute> { entry -> RotationScreen(entry.toRoute<RotationRoute>(), onBack = back) }
            composable<RecipesRoute> { RecipesScreen(menu, onRecipe = { navController.navigate(RecipeRoute(it)) }, fab = fab) }
            composable<RecipeRoute> { entry -> RecipeScreen(entry.toRoute<RecipeRoute>(), onBack = back) }
            composable<ProductRoute> { entry -> ProductScreen(entry.toRoute<ProductRoute>(), onBack = back, fab = fab) }
            composable<HistoryRoute> { HistoryScreen(onBack = back) }
            composable<SettingsRoute> { SettingsScreen(onBack = back) }
        }
        HomeScan(scanning, onClose = { scanning = false }, onProduct = { navController.navigate(ProductRoute(it.productId, it.barcodeId)) })
    }
}
