package io.github.leand12.grocy.client.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Se há rede. No telemóvel vem do Android; na web, a app só existe com rede. */
interface Connectivity {
    val online: StateFlow<Boolean>
}

class AlwaysOnline : Connectivity {
    override val online: StateFlow<Boolean> = MutableStateFlow(true)
}

/** Pede ao sistema que sincronize quando a rede voltar, mesmo com a app fechada (no Android, o WorkManager). */
fun interface SyncScheduler {
    fun whenOnline()
}

/**
 * Quem pede as sincronizações (docs/modelo-de-dados.md, Fluxo): o arranque, cada alteração e a rede a
 * voltar. Corre uma de cada vez; os pedidos que chegam durante uma juntam-se num só, por isso riscar
 * dez itens seguidos não faz dez pushes.
 */
class SyncRunner(
    private val account: Account,
    private val sync: Sync,
    connectivity: Connectivity,
    private val scheduler: SyncScheduler,
    scope: CoroutineScope,
) {
    private val requests = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch { for (request in requests) runOnce() }
        scope.launch { connectivity.online.collect { if (it) request() } }
    }

    fun request() {
        requests.trySend(Unit)
    }

    private suspend fun runOnce() {
        if (account.current.value !is AccountState.SignedIn) return
        try {
            sync.sync()
        } catch (e: CancellationException) {
            throw e
        } catch (_: NetworkFailure) {
            scheduler.whenOnline()
        } catch (_: Exception) {
            // Com o token recusado, a conta já voltou à entrada; outro erro fica para a próxima sincronização.
        }
    }
}
