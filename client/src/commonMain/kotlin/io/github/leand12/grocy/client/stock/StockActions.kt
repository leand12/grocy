package io.github.leand12.grocy.client.stock

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.Stock
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.put_list_done
import io.github.leand12.grocy.client.resources.recipe_cooked
import io.github.leand12.grocy.client.resources.recipe_listed_done
import io.github.leand12.grocy.client.resources.stock_already_undone
import io.github.leand12.grocy.client.resources.stock_failed
import io.github.leand12.grocy.client.resources.stock_no_change
import io.github.leand12.grocy.client.resources.stock_not_in_family
import io.github.leand12.grocy.client.resources.stock_not_enough
import io.github.leand12.grocy.client.resources.stock_same_place
import io.github.leand12.grocy.client.resources.stock_undone
import io.github.leand12.grocy.client.resources.undo
import io.github.leand12.grocy.client.resources.undo_conflict
import io.github.leand12.grocy.stock.BatchDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.koin.compose.koinInject

/** O que o ecrã mostra depois de uma operação de stock. */
sealed interface StockEvent {
    /** Feita: o aviso diz o que mudou e oferece "Desfazer" (docs/fluxos.md, Regras comuns). */
    data class Done(val batch: BatchDto) : StockEvent

    data class Undone(val batch: BatchDto) : StockEvent

    data class Listed(val listName: String) : StockEvent

    /** "Pôr na lista o que falta" de uma receita. */
    data class ListedMany(val count: Int, val listName: String) : StockEvent

    /** Cozinhar descontou: "Descontado", com "Desfazer" (docs/fluxos.md, percurso 5). */
    data class Cooked(val batch: BatchDto, val recipe: String) : StockEvent

    data class Notice(val message: StringResource) : StockEvent

    data class Failed(val message: StringResource) : StockEvent
}

/**
 * Corre as operações de stock de um ecrã, uma de cada vez: sem confirmações, e com o "Desfazer" logo
 * a seguir. [scope] é o do ViewModel, para uma operação não parar a meio ao rodar o ecrã; [afterChange]
 * corre depois de cada operação feita ([StockEvent.Done]) ou desfeita ([StockEvent.Undone]).
 */
class StockActions(private val stock: Stock, private val scope: CoroutineScope, private val afterChange: suspend (StockEvent) -> Unit = {}) {
    private val busyState = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = busyState.asStateFlow()
    private val runningState = MutableStateFlow<Any?>(null)

    /**
     * Em que se tocou, enquanto a operação corre: a chave dada a [run] ou a [save] (a ação de um botão, o lote de uma
     * linha), para a roda aparecer só aí (docs/fluxos.md, Esperar pela rede). Null sem chave ou sem nada a correr.
     */
    val running: StateFlow<Any?> = runningState.asStateFlow()
    private val channel = Channel<StockEvent>(Channel.BUFFERED)
    val events: Flow<StockEvent> = channel.receiveAsFlow()

    fun run(key: Any? = null, operation: suspend Stock.() -> BatchDto) = launch(key) { StockEvent.Done(stock.operation()).also { afterChange(it) } }

    /** A chave é o próprio batch, para a roda aparecer na linha dele no histórico. */
    fun undo(batchId: String) = launch(batchId) { StockEvent.Undone(stock.undo(batchId)).also { afterChange(it) } }

    /** Uma alteração que não é um batch (corrigir um lote): sem "Desfazer", só o aviso [done]. */
    fun save(done: StringResource, key: Any? = null, change: suspend Stock.() -> Unit) = launch(key) {
        stock.change()
        StockEvent.Notice(done)
    }

    fun send(event: StockEvent) {
        channel.trySend(event)
    }

    private fun launch(key: Any?, block: suspend () -> StockEvent) {
        if (busyState.value) return
        busyState.value = true
        runningState.value = key
        scope.launch {
            val event = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiFailure) {
                StockEvent.Failed(failureMessage(e.code))
            } catch (_: Exception) {
                StockEvent.Failed(Res.string.stock_failed)
            } finally {
                runningState.value = null
                busyState.value = false
            }
            channel.send(event)
        }
    }
}

private fun failureMessage(code: String): StringResource = when (code) {
    "not_enough_stock" -> Res.string.stock_not_enough
    "no_change" -> Res.string.stock_no_change
    "same_place" -> Res.string.stock_same_place
    "undo_conflict" -> Res.string.undo_conflict
    "already_undone" -> Res.string.stock_already_undone
    "not_in_family" -> Res.string.stock_not_in_family
    else -> Res.string.stock_failed
}

/** Mostra os avisos de [actions]: o que se fez, com "Desfazer", ou porque não deu. [recipes] dá nome às receitas cozinhadas. */
@Composable
fun StockSnackbars(actions: StockActions, snackbar: SnackbarHostState, recipes: Map<String, String> = emptyMap()) {
    val store = koinInject<HouseStore>()
    val account = koinInject<Account>()
    // O nome da receita chega depois de a ler; o efeito vê sempre o mais recente.
    val names by rememberUpdatedState(recipes)
    LaunchedEffect(actions) {
        actions.events.collect { event ->
            val house = store.house.value ?: return@collect
            when (event) {
                is StockEvent.Done -> {
                    val result = snackbar.showSnackbar(
                        describe(event.batch, house, account.userId, names),
                        actionLabel = getString(Res.string.undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) actions.undo(event.batch.id)
                }
                is StockEvent.Undone -> {
                    // "Desfeito: gastaste 1 L…", mas "Desfeito: Ana gastou 1 L…".
                    val text = describe(event.batch, house, account.userId, names)
                    val what = if (event.batch.userId == account.userId) text.replaceFirstChar { it.lowercase() } else text
                    snackbar.showSnackbar(getString(Res.string.stock_undone, what))
                }
                is StockEvent.Listed -> snackbar.showSnackbar(getString(Res.string.put_list_done, event.listName))
                is StockEvent.ListedMany -> snackbar.showSnackbar(getPluralString(Res.plurals.recipe_listed_done, event.count, event.count, event.listName))
                is StockEvent.Cooked -> {
                    val result = snackbar.showSnackbar(
                        getString(Res.string.recipe_cooked, event.recipe),
                        actionLabel = getString(Res.string.undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) actions.undo(event.batch.id)
                }
                is StockEvent.Notice -> snackbar.showSnackbar(getString(event.message))
                is StockEvent.Failed -> snackbar.showSnackbar(getString(event.message))
            }
        }
    }
}
