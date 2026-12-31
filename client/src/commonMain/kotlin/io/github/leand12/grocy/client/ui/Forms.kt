package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.discard
import io.github.leand12.grocy.client.resources.discard_text
import io.github.leand12.grocy.client.resources.discard_title
import io.github.leand12.grocy.client.resources.keep_editing
import io.github.leand12.grocy.client.resources.save
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Os avisos da app (docs/clientes.md, Formulários). O estado é um só, e cada ecrã desenha-o no seu
 * Scaffold, por cima do botão de ler. [show] corre na app, e não no ecrã que o pede: "«Arroz» guardado"
 * continua no ecrã para onde se volta, depois de o formulário fechar.
 */
class Messages(val host: SnackbarHostState, private val scope: CoroutineScope) {
    fun show(text: String) {
        scope.launch { host.showSnackbar(text) }
    }
}

val LocalMessages = staticCompositionLocalOf<Messages> { error("Os avisos só existem dentro da app") }

@Composable
fun rememberMessages(): Messages {
    val scope = rememberCoroutineScope()
    return remember { Messages(SnackbarHostState(), scope) }
}

/**
 * O que está dentro de um botão que espera pela rede (docs/fluxos.md, Esperar pela rede): enquanto o pedido corre
 * ([busy]), a roda por cima. O conteúdo fica lá, invisível, por isso o botão não muda de largura nem empurra o que
 * está ao lado. Serve qualquer botão; quem o usa desliga-o enquanto [busy].
 */
@Composable
fun BusyContent(busy: Boolean, content: @Composable RowScope.() -> Unit) {
    Box(contentAlignment = Alignment.Center) {
        Row(Modifier.alpha(if (busy) 0f else 1f), verticalAlignment = Alignment.CenterVertically, content = content)
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
    }
}

/** Um botão que espera pela rede: desativado e com a roda enquanto [busy] (ver [BusyContent]). */
@Composable
fun BusyButton(onClick: () -> Unit, busy: Boolean, label: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick, modifier, enabled = enabled && !busy) { BusyContent(busy) { Text(label) } }
}

/** O "Guardar" de um formulário: só fica ativo com [dirty]. */
@Composable
fun SaveButton(onClick: () -> Unit, dirty: Boolean, busy: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, label: String = stringResource(Res.string.save)) =
    BusyButton(onClick, busy, label, modifier, enabled = enabled && dirty)

/**
 * A roda no lugar de um ícone, enquanto o que se tocou espera pela rede. Ocupa o mesmo que o ícone ([size]: 24 dp numa
 * linha, 40 dp no lugar de uma imagem, 18 dp num chip), para nada mudar de sítio.
 */
@Composable
fun BusyIcon(size: Dp = 24.dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size((size - 4.dp).coerceAtMost(20.dp)), strokeWidth = 2.dp)
    }
}

/**
 * Em que se tocou num ecrã onde vários botões mandam pedidos com o mesmo [busy], para a roda ficar só nesse. Esquece-se
 * quando o pedido acaba, para o pedido seguinte, de outro botão, não pôr a roda no sítio errado.
 */
@Composable
fun <T : Any> rememberTapped(busy: Boolean): MutableState<T?> {
    val tapped = remember { mutableStateOf<T?>(null) }
    LaunchedEffect(busy) { if (!busy) tapped.value = null }
    return tapped
}

/**
 * Fecha um painel ou um diálogo só quando o pedido que ele mandou acaba (docs/fluxos.md, Esperar pela rede): até lá,
 * fica aberto, com a roda onde se tocou. Devolve o que se chama em vez de fechar; sem nada a correr, fecha logo.
 * [busy] é o de quem corre o pedido, lido sem atraso: o estado do ecrã só vê o pedido começar um frame depois, e o
 * painel fechava antes de tempo.
 */
@Composable
fun rememberCloseWhenDone(busy: StateFlow<Boolean>): (close: () -> Unit) -> Unit = rememberCloseWhenDone(busy) { it }

/** O mesmo, quando o pedido a correr é uma parte de um estado que muda sem atraso ([running] diz qual). */
@Composable
fun <T> rememberCloseWhenDone(state: StateFlow<T>, running: (T) -> Boolean): (close: () -> Unit) -> Unit {
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val isRunning by rememberUpdatedState(running)
    LaunchedEffect(pending) {
        val close = pending ?: return@LaunchedEffect
        state.first { !isRunning(it) }
        pending = null
        close()
    }
    return remember(state) { { close -> if (isRunning(state.value)) pending = close else close() } }
}

/**
 * Sair de um ecrã de formulário (docs/fluxos.md, Regras comuns): com alterações por guardar, pergunta
 * antes; sem elas, [onBack]. Serve para a seta, e o voltar do sistema faz o mesmo.
 */
@Composable
fun rememberLeave(dirty: Boolean, onBack: () -> Unit): () -> Unit {
    var asking by remember { mutableStateOf(false) }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = dirty, onBackCompleted = { asking = true })
    if (asking) DiscardDialog(onDiscard = { asking = false; onBack() }, onKeep = { asking = false })
    return { if (dirty) asking = true else onBack() }
}

/** O estado de um painel com um formulário, e o que o fecha: [leave] pergunta antes, como arrastá-lo para baixo. */
@OptIn(ExperimentalMaterial3Api::class)
class FormSheetState(val sheet: SheetState, val leave: () -> Unit)

/**
 * Um painel com um formulário: com alterações por guardar, fechá-lo (arrastar, tocar fora, voltar ou
 * "Cancelar") pergunta antes. Abre sempre inteiro.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberFormSheetState(dirty: Boolean, onDismiss: () -> Unit): FormSheetState {
    val current by rememberUpdatedState(dirty)
    var asking by remember { mutableStateOf(false) }
    // Abre logo inteiro, sem parar a meio, como os outros painéis (rememberFullSheetState).
    val sheet = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded), confirmValueChange = { value ->
        if (value == SheetValue.Hidden && current) {
            asking = true
            false
        } else {
            true
        }
    })
    if (asking) DiscardDialog(onDiscard = { asking = false; onDismiss() }, onKeep = { asking = false })
    return FormSheetState(sheet) { if (current) asking = true else onDismiss() }
}

/**
 * "Descartar alterações?": [onDiscard] sai sem guardar, e [onKeep] fica onde estava. Serve também ao modo Reordenar do
 * catálogo, que guarda como um formulário.
 */
@Composable
fun DiscardDialog(onDiscard: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(Res.string.discard_title)) },
        text = { Text(stringResource(Res.string.discard_text)) },
        confirmButton = { TextButton(onDiscard) { Text(stringResource(Res.string.discard)) } },
        dismissButton = { TextButton(onKeep) { Text(stringResource(Res.string.keep_editing)) } },
    )
}
