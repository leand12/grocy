package io.github.leand12.grocy.client

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import coil3.compose.setSingletonImageLoaderFactory
import io.github.leand12.grocy.client.catalog.CatalogRoute
import io.github.leand12.grocy.client.catalog.CatalogScreen
import io.github.leand12.grocy.client.catalog.ProductEditRoute
import io.github.leand12.grocy.client.catalog.ProductEditScreen
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.MealRef
import io.github.leand12.grocy.client.data.SyncRunner
import io.github.leand12.grocy.client.list.ListScreen
import io.github.leand12.grocy.client.plan.PlanScreen
import io.github.leand12.grocy.client.plan.RotationRoute
import io.github.leand12.grocy.client.plan.RotationScreen
import io.github.leand12.grocy.client.plan.RotationsRoute
import io.github.leand12.grocy.client.plan.RotationsScreen
import io.github.leand12.grocy.client.putaway.ArrivalScreen
import io.github.leand12.grocy.client.recipes.RecipeEditRoute
import io.github.leand12.grocy.client.recipes.RecipeEditScreen
import io.github.leand12.grocy.client.recipes.RecipeRoute
import io.github.leand12.grocy.client.recipes.RecipeScreen
import io.github.leand12.grocy.client.recipes.RecipesScreen
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.app_name
import io.github.leand12.grocy.client.resources.catalog
import io.github.leand12.grocy.client.resources.history
import io.github.leand12.grocy.client.resources.ic_history
import io.github.leand12.grocy.client.resources.ic_inventory_2
import io.github.leand12.grocy.client.resources.ic_settings
import io.github.leand12.grocy.client.resources.settings
import io.github.leand12.grocy.client.scan.CodeField
import io.github.leand12.grocy.client.scan.HomeScan
import io.github.leand12.grocy.client.scan.HomeScanState
import io.github.leand12.grocy.client.scan.HomeScanViewModel
import io.github.leand12.grocy.client.scan.ScanFab
import io.github.leand12.grocy.client.scan.canScanBarcodes
import io.github.leand12.grocy.client.settings.SettingsScreen
import io.github.leand12.grocy.client.stock.HistoryScreen
import io.github.leand12.grocy.client.stock.PantryScreen
import io.github.leand12.grocy.client.stock.ProductRoute
import io.github.leand12.grocy.client.stock.ProductScreen
import io.github.leand12.grocy.client.today.TodayScreen
import io.github.leand12.grocy.client.ui.LocalHasSidebar
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.MenuActions
import io.github.leand12.grocy.client.ui.SyncOnReturn
import io.github.leand12.grocy.client.ui.imageLoader
import io.github.leand12.grocy.client.ui.rememberMessages
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** A partir desta largura, a navegação passa para uma barra lateral (docs/fluxos.md, Navegação). */
private val WIDE = 840.dp

/**
 * A app, depois de entrar, igual no Android e na web. Num ecrã estreito, os cinco separadores ficam
 * numa barra em baixo; num largo, numa barra lateral com o campo para escrever um código.
 */
@Composable
fun App() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStack.collectAsState()
    var scanning by remember { mutableStateOf(false) }
    val homeScan = koinViewModel<HomeScanViewModel>()
    // Enquanto o servidor procura o código lido, a roda fica no botão de ler ou no campo da barra lateral.
    val homeScanState by homeScan.state.collectAsState()
    val searching = homeScanState == HomeScanState.Searching
    val account = koinInject<Account>()
    // As imagens da casa vão com a sessão de quem entrou (docs/imagens.md).
    setSingletonImageLoaderFactory { context -> imageLoader(context, account) }
    BrowserHistory(navController)
    SyncOnReturn(koinInject<SyncRunner>())

    // Um ecrã interior (uma receita, a rotação) pertence ao separador que está por baixo dele.
    val places = Tab.entries.map { it.route } + listOf(HistoryRoute, CatalogRoute, SettingsRoute)
    val place = backStack.lastOrNull { entry -> places.any { entry.destination.hasRoute(it::class) } }
    val isAt = { route: Any -> place?.destination?.hasRoute(route::class) == true }
    val goTo = { route: Any ->
        // Tocar no separador onde já se está volta ao início dele; o "Hoje" é o início de tudo.
        val start = navController.graph.findStartDestination()
        if (start.hasRoute(route::class) || !navController.popBackStack(route, inclusive = false)) navController.navigate(route) {
            // Voltar a um separador repõe onde se estava nele.
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Os avisos são da app, para sobreviverem ao ecrã que os pede (docs/clientes.md, Formulários).
    CompositionLocalProvider(LocalMessages provides rememberMessages()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= WIDE
            // O botão de ler aparece em todos os ecrãs do Android; na web, só num ecrã estreito, porque num
            // largo o campo está na barra lateral. A Lista tem o seu, que risca.
            val fab = @Composable { if (canScanBarcodes || !wide) ScanFab(searching) { scanning = true } }
            // A navegação mantém-se montada ao mudar a largura da janela.
            CompositionLocalProvider(LocalHasSidebar provides wide) {
                Scaffold(
                    contentWindowInsets = WindowInsets(0),
                    bottomBar = {
                        if (!wide) NavigationBar {
                            Tab.entries.forEach { tab ->
                                val selected = isAt(tab.route)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { goTo(tab.route) },
                                    icon = { Icon(painterResource(if (selected) tab.selectedIcon else tab.icon), contentDescription = null) },
                                    label = { Text(stringResource(tab.label)) },
                                )
                            }
                        }
                    },
                ) { padding ->
                    // A app desenha por baixo das barras do sistema, por isso o teclado já não encolhe a janela. Os
                    // ecrãs acabam acima dele, para não tapar o campo onde se escreve. A barra de baixo fica por baixo
                    // do teclado, por isso só conta a parte do teclado que passa dela.
                    Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                        if (wide) Sidebar(isAt, goTo, searching, onCode = homeScan::read)
                        Screens(navController, fab, Modifier.weight(1f))
                    }
                }
            }
            HomeScan(scanning, onClose = { scanning = false }, onProduct = { navController.navigate(ProductRoute(it.productId, it.barcodeId)) }, vm = homeScan)
        }
    }
}

/** A barra lateral: o campo do código, os cinco separadores e, em baixo, o Histórico, o Catálogo e as Definições. */
@Composable
private fun Sidebar(isAt: (Any) -> Boolean, goTo: (Any) -> Unit, searching: Boolean, onCode: (String) -> Unit) {
    PermanentDrawerSheet(Modifier.width(280.dp)) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            // Numa janela baixa, a barra inteira pode rolar, incluindo as opções do fim.
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 12.dp)) {
                Text(stringResource(Res.string.app_name), Modifier.padding(start = 16.dp, top = 20.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge)
                CodeField(onCode, Modifier.fillMaxWidth().padding(bottom = 12.dp), searching = searching)
                Tab.entries.forEach { tab ->
                    val selected = isAt(tab.route)
                    NavigationDrawerItem(
                        label = { Text(stringResource(tab.label)) },
                        selected = selected,
                        onClick = { goTo(tab.route) },
                        icon = { Icon(painterResource(if (selected) tab.selectedIcon else tab.icon), contentDescription = null) },
                    )
                }
                Spacer(Modifier.weight(1f))
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                NavigationDrawerItem(
                    label = { Text(stringResource(Res.string.history)) },
                    selected = isAt(HistoryRoute),
                    onClick = { goTo(HistoryRoute) },
                    icon = { Icon(painterResource(Res.drawable.ic_history), contentDescription = null) },
                )
                NavigationDrawerItem(
                    label = { Text(stringResource(Res.string.catalog)) },
                    selected = isAt(CatalogRoute),
                    onClick = { goTo(CatalogRoute) },
                    icon = { Icon(painterResource(Res.drawable.ic_inventory_2), contentDescription = null) },
                )
                NavigationDrawerItem(
                    label = { Text(stringResource(Res.string.settings)) },
                    selected = isAt(SettingsRoute),
                    onClick = { goTo(SettingsRoute) },
                    icon = { Icon(painterResource(Res.drawable.ic_settings), contentDescription = null) },
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
        }
    }
}

/** Os ecrãs e a navegação entre eles. */
@Composable
private fun Screens(navController: NavHostController, fab: @Composable () -> Unit, modifier: Modifier) {
    val menu = MenuActions(
        onHistory = { navController.navigate(HistoryRoute) { launchSingleTop = true } },
        onCatalog = { navController.navigate(CatalogRoute) { launchSingleTop = true } },
        onSettings = { navController.navigate(SettingsRoute) { launchSingleTop = true } },
    )
    val back: () -> Unit = { navController.popBackStack() }
    val product = { id: String -> navController.navigate(ProductRoute(id)) }
    val recipe = { id: String, servings: String?, meal: MealRef? -> navController.navigate(RecipeRoute(id, servings, meal?.date, meal?.slotId)) }
    NavHost(navController, startDestination = TodayRoute, modifier = modifier) {
        composable<TodayRoute> {
            TodayScreen(menu, onProduct = product, onLot = { id, lot -> navController.navigate(ProductRoute(id, lotId = lot)) }, onRecipe = recipe, fab = fab)
        }
        composable<PantryRoute> { PantryScreen(menu, onProduct = product, onEdit = { navController.navigate(ProductEditRoute(it)) }, fab = fab) }
        composable<ListRoute> { ListScreen(menu, onArrived = { navController.navigate(ArrivalRoute) }) }
        composable<ArrivalRoute> { ArrivalScreen(onBack = back) }
        composable<PlanRoute> {
            PlanScreen(
                menu,
                onRecipe = recipe,
                onRotations = { navController.navigate(RotationsRoute) },
                onRotation = { navController.navigate(it) },
                fab = fab,
            )
        }
        composable<RotationsRoute> { RotationsScreen(onBack = back, onRotation = { navController.navigate(it) }) }
        composable<RotationRoute> { entry -> RotationScreen(entry.toRoute<RotationRoute>(), onBack = back) }
        composable<RecipesRoute> { RecipesScreen(menu, onRecipe = { recipe(it, null, null) }, onNew = { navController.navigate(RecipeEditRoute()) }, fab = fab) }
        composable<RecipeRoute> { entry ->
            val route = entry.toRoute<RecipeRoute>()
            RecipeScreen(route, onBack = back, onEdit = { navController.navigate(RecipeEditRoute(route.id)) })
        }
        composable<RecipeEditRoute> { entry ->
            RecipeEditScreen(
                entry.toRoute<RecipeEditRoute>(),
                onBack = back,
                // A receita acabada de criar abre no lugar do formulário.
                onCreated = { id -> navController.navigate(RecipeRoute(id)) { popUpTo<RecipeEditRoute> { inclusive = true } } },
                // Apagada, a receita aberta por trás já não existe.
                onDeleted = { if (!navController.popBackStack<RecipesRoute>(inclusive = false)) navController.navigate(RecipesRoute) },
            )
        }
        composable<ProductRoute> { entry ->
            ProductScreen(entry.toRoute<ProductRoute>(), onBack = back, onEdit = { navController.navigate(ProductEditRoute(it)) }, fab = fab)
        }
        composable<CatalogRoute> {
            // Um produto abre o formulário, como as outras linhas do catálogo; "Novo produto" abre-o vazio.
            CatalogScreen(onBack = back, onProduct = { id -> navController.navigate(ProductEditRoute(id)) })
        }
        composable<ProductEditRoute> { entry ->
            ProductEditScreen(
                entry.toRoute<ProductEditRoute>(),
                onBack = back,
                // O produto acabado de criar abre no lugar do formulário novo, para lhe juntar os códigos.
                onCreated = { id -> navController.navigate(ProductEditRoute(id, created = true)) { popUpTo<ProductEditRoute> { inclusive = true } } },
            )
        }
        composable<HistoryRoute> { HistoryScreen(onBack = back) }
        composable<SettingsRoute> { SettingsScreen(onBack = back) }
    }
}
