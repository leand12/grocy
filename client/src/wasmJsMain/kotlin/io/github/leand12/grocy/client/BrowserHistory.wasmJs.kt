package io.github.leand12.grocy.client

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.ExperimentalBrowserHistoryApi
import androidx.navigation.NavHostController
import androidx.navigation.bindToNavigation
import kotlinx.browser.window

/**
 * Liga a pilha da navegação ao histórico do browser. Os endereços são só o nome do ecrã: recarregar a
 * página volta ao "Hoje", porque as receitas e o plano vêm da rede e a sessão é que conta.
 */
@OptIn(ExperimentalBrowserHistoryApi::class)
@Composable
actual fun BrowserHistory(navController: NavHostController) {
    LaunchedEffect(navController) { window.bindToNavigation(navController, ::webPath) }
}
