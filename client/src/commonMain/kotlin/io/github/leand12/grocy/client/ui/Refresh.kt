package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.leand12.grocy.client.data.Sync
import io.github.leand12.grocy.client.data.SyncRunner
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.sync_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/**
 * Corre [block] enquanto o ecrã está à vista: ao abri-lo, e outra vez ao voltar à app (no Android,
 * vindo de outra app; na web, ao separador). Para quando deixa de estar (docs/clientes.md, Sincronização).
 */
@Composable
fun WhileVisible(vararg keys: Any?, block: suspend CoroutineScope.() -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, *keys) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED, block) }
}

/** Voltar à app vai buscar o que os outros mudaram. Ao entrar, o arranque já pediu a sincronização. */
@Composable
fun SyncOnReturn(runner: SyncRunner) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.currentStateFlow
            .map { it.isAtLeast(Lifecycle.State.STARTED) }
            .distinctUntilChanged()
            .drop(1)
            .filter { it }
            .collect { runner.request() }
    }
}

/**
 * Puxar o ecrã para baixo (docs/clientes.md, Sincronização): envia a outbox, faz um pull e depois lê
 * outra vez o que o ecrã pede à API ([reload]). [scope] é o do ViewModel, como nas operações de stock.
 */
class PullRefresh(private val sync: Sync, private val scope: CoroutineScope, private val reload: suspend () -> Unit = {}) {
    private val running = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = running.asStateFlow()
    private val failures = Channel<Unit>(Channel.CONFLATED)
    val failed: Flow<Unit> = failures.receiveAsFlow()

    fun start() {
        if (running.value) return
        running.value = true
        scope.launch {
            try {
                sync.sync()
                reload()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Com o token recusado, a conta já voltou à entrada; o resto fica num aviso.
                failures.send(Unit)
            } finally {
                running.value = false
            }
        }
    }
}

/** O conteúdo de um separador, que se atualiza ao puxá-lo para baixo. Uma falha fica num aviso. */
@Composable
fun PullRefreshBox(refresh: PullRefresh, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val refreshing by refresh.refreshing.collectAsStateWithLifecycle()
    val host = LocalMessages.current.host
    LaunchedEffect(refresh) { refresh.failed.collect { host.showSnackbar(getString(Res.string.sync_failed)) } }
    PullToRefreshBox(refreshing, onRefresh = refresh::start, modifier = modifier, content = content)
}
