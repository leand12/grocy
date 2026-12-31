package io.github.leand12.grocy.client.scan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.client.data.Catalog
import io.github.leand12.grocy.client.data.CodeLookup
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.close
import io.github.leand12.grocy.client.resources.ic_barcode_scanner
import io.github.leand12.grocy.client.resources.scan_action
import io.github.leand12.grocy.client.resources.scan_failed
import io.github.leand12.grocy.client.resources.scan_needs_network
import io.github.leand12.grocy.client.resources.unknown_title
import io.github.leand12.grocy.client.ui.ActionTooltip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Onde está a leitura de um código em casa. */
sealed interface HomeScanState {
    data object Idle : HomeScanState

    /** A perguntar ao servidor de quem é o código. */
    data object Searching : HomeScanState

    /** Código desconhecido, com rede: "Que produto é?". */
    data class Identify(val code: String) : HomeScanState

    /** Não deu para continuar: sem rede para um código desconhecido, ou a pesquisa falhou. */
    data class Stopped(val message: StringResource) : HomeScanState
}

/**
 * Ler um código fora da lista (docs/fluxos.md, percurso 3): lê-se primeiro e escolhe-se a ação depois,
 * na ficha do produto. Um código desconhecido passa pelo Open Food Facts.
 */
class HomeScanViewModel(private val catalog: Catalog, private val connectivity: Connectivity) : ViewModel() {
    private val stateFlow = MutableStateFlow<HomeScanState>(HomeScanState.Idle)
    val state: StateFlow<HomeScanState> = stateFlow.asStateFlow()
    private val found = Channel<CodeLookup.Known>(Channel.BUFFERED)

    /** O produto lido, para abrir a ficha. */
    val products = found.receiveAsFlow()

    fun read(code: String) {
        val online = connectivity.online.value
        stateFlow.value = HomeScanState.Searching
        viewModelScope.launch {
            stateFlow.value = try {
                when (val lookup = catalog.lookup(code, online)) {
                    is CodeLookup.Known -> HomeScanState.Idle.also { found.send(lookup) }
                    is CodeLookup.Unknown -> if (online) HomeScanState.Identify(lookup.code) else HomeScanState.Stopped(Res.string.scan_needs_network)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                HomeScanState.Stopped(Res.string.scan_failed)
            }
        }
    }

    fun identified(known: CodeLookup.Known) {
        stateFlow.value = HomeScanState.Idle
        found.trySend(known)
    }

    fun dismiss() {
        stateFlow.value = HomeScanState.Idle
    }
}

/**
 * O botão de ler códigos (docs/fluxos.md, Navegação). Enquanto o servidor procura o código lido ([searching]), a roda fica
 * no lugar do ícone, e outro toque não faz nada.
 */
@Composable
fun ScanFab(searching: Boolean = false, onClick: () -> Unit) {
    val label = stringResource(Res.string.scan_action)
    ActionTooltip(label) {
        FloatingActionButton({ if (!searching) onClick() }) {
            if (searching) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) else Icon(painterResource(Res.drawable.ic_barcode_scanner), label)
        }
    }
}

/**
 * O leitor e o que vem a seguir, por cima de qualquer separador: um código conhecido abre a ficha
 * ([onProduct]); um desconhecido pergunta que produto é.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScan(scanning: Boolean, onClose: () -> Unit, onProduct: (CodeLookup.Known) -> Unit, vm: HomeScanViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.products.collect(onProduct) }
    if (scanning) {
        val read = { code: String ->
            onClose()
            vm.read(code)
        }
        // Na web não há câmara: o botão abre só o campo.
        if (canScanBarcodes) ScanDialog(onCode = read, onDismiss = onClose) else CodeDialog(onCode = read, onDismiss = onClose)
    }
    when (val current = state) {
        is HomeScanState.Identify -> IdentifySheet(current.code, onIdentified = vm::identified, onDismiss = vm::dismiss)
        is HomeScanState.Stopped -> ModalBottomSheet(onDismissRequest = vm::dismiss) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (current.message == Res.string.scan_needs_network) {
                    Text(stringResource(Res.string.unknown_title), style = MaterialTheme.typography.headlineSmall)
                }
                Text(stringResource(current.message), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Button(vm::dismiss) { Text(stringResource(Res.string.close)) }
                }
            }
        }
        HomeScanState.Searching, HomeScanState.Idle -> Unit
    }
}
