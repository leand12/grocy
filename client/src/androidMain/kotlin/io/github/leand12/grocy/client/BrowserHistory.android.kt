package io.github.leand12.grocy.client

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController

// No Android, o botão de voltar do sistema já anda pela pilha da navegação.
@Composable
actual fun BrowserHistory(navController: NavHostController) = Unit
