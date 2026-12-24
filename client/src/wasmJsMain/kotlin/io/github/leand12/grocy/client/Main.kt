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
    usePortuguese()
    startKoin { modules(appModules(webModule())) }
    ComposeViewport(document.body!!) { Root() }
}

/**
 * A app é só em pt-PT (docs/clientes.md, Língua), mas o Compose escolhe a língua do Material (o calendário, o relógio,
 * os nomes dos meses) pela do browser, e num browser em inglês ficavam em inglês. Lê-a uma vez, de
 * `navigator.languages`, na primeira vez que precisa dela; por isso isto corre antes de tudo.
 */
@OptIn(ExperimentalWasmJsInterop::class)
private fun usePortuguese(): Unit =
    js("Object.defineProperty(window.navigator, 'languages', { get: function () { return ['pt-PT']; }, configurable: true })")
