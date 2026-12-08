package io.github.leand12.grocy.client

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import io.github.leand12.grocy.client.di.appModules
import io.github.leand12.grocy.client.di.webModule
import kotlinx.browser.document
import org.koin.core.context.startKoin

/** Arranque no browser: a app ocupa a página inteira. */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    startKoin { modules(appModules(webModule())) }
    ComposeViewport(document.body!!) { Root() }
}
