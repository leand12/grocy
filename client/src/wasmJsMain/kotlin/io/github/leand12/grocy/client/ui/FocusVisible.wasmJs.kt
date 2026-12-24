package io.github.leand12.grocy.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import kotlinx.browser.window
import org.w3c.dom.events.KeyboardEvent

// Na web, um clique com o rato também foca o botão, e o anel ficava em tudo o que se clicou. Decide-se como os browsers
// decidem o :focus-visible: uma tecla mostra o foco (um atalho com Ctrl, Alt ou Cmd não), um clique ou um toque
// esconde-o. Escuta-se a janela na fase de captura, antes do Compose, para o clique que foca um botão já o encontrar
// escondido. Começa visível: no primeiro Tab ainda não há nada focado, e a tecla não passaria por aqui a tempo.
private val keyboard = mutableStateOf(true)
private var listening = false

@Composable
actual fun focusVisible(): Boolean {
    if (!listening) {
        listening = true
        window.addEventListener("keydown", { event ->
            val key = event as? KeyboardEvent
            if (key != null && !key.ctrlKey && !key.altKey && !key.metaKey) keyboard.value = true
        }, true)
        window.addEventListener("pointerdown", { keyboard.value = false }, true)
    }
    return keyboard.value
}
