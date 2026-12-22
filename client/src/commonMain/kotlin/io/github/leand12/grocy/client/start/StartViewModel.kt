package io.github.leand12.grocy.client.start

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.AccountState
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.InvalidServer
import io.github.leand12.grocy.client.data.NetworkFailure
import io.github.leand12.grocy.client.data.Preparation
import io.github.leand12.grocy.client.data.Sync
import io.github.leand12.grocy.client.data.SyncRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Os passos da primeira utilização (docs/fluxos.md, percurso 7). [Done] é a app. */
enum class Step { Loading, Server, Setup, Login, Downloading, Prepare, Done }

/** O que pode correr mal à entrada; o ecrã traduz cada caso em texto. */
sealed interface StartError {
    data object Network : StartError
    data object NotUrl : StartError
    data object NotHttps : StartError
    data object TooManyAttempts : StartError
    data object MissingFields : StartError
    data object ShortPassword : StartError

    /** Um erro da API, pelo código (docs/autenticacao.md, Erros). */
    data class Api(val code: String) : StartError
}

data class StartState(
    val step: Step = Step.Loading,
    /** No telemóvel escreve-se o endereço do servidor; na web, a app vem dele. */
    val askServer: Boolean = true,
    val server: String = "",
    val username: String = "",
    val deviceName: String = "",
    /** O servidor recusou o token deste dispositivo. */
    val expired: Boolean = false,
    /** A descarga é a primeira depois de entrar: numa casa vazia, segue-se "Preparar a casa". */
    val firstRun: Boolean = false,
    /** "Preparar a casa" só sugere as categorias e os produtos básicos se ainda não houver categorias, porque os nomes são únicos. */
    val suggestCategories: Boolean = true,
    val busy: Boolean = false,
    val error: StartError? = null,
)

private class StartFailure(val error: StartError) : Exception()

class StartViewModel(
    private val account: Account,
    private val store: HouseStore,
    private val sync: Sync,
    private val runner: SyncRunner,
) : ViewModel() {
    private val mutable = MutableStateFlow(StartState(askServer = !account.isWeb, deviceName = account.deviceName.orEmpty()))
    val state: StateFlow<StartState> = mutable.asStateFlow()

    init {
        viewModelScope.launch {
            account.restore()
            when (val current = account.current.value) {
                is AccountState.SignedIn -> if (store.load().cursor == 0L) download(firstRun = false) else done(refresh = true)
                is AccountState.SignedOut -> signedOut(current)
                AccountState.Loading -> Unit
            }
            // Um token revogado ou "Terminar sessão", em qualquer ecrã da app, trazem de volta à entrada.
            account.current.collect { if (it is AccountState.SignedOut && state.value.step == Step.Done) signedOut(it) }
        }
    }

    fun submitServer(input: String) = act {
        val server = account.checkServer(input)
        mutable.update { it.copy(server = server) }
        goToSetupOrLogin(server)
    }

    fun submitSetup(code: String, username: String, displayName: String, password: String) = act {
        if (code.isBlank() || username.isBlank() || displayName.isBlank()) throw StartFailure(StartError.MissingFields)
        if (password.length < 8) throw StartFailure(StartError.ShortPassword)
        val user = username.trim().lowercase()
        account.setup(state.value.server, code.trim(), user, displayName.trim(), password)
        mutable.update { it.copy(username = user) }
        download(firstRun = true)
    }

    fun submitLogin(username: String, password: String, deviceName: String) = act {
        if (username.isBlank() || password.isEmpty()) throw StartFailure(StartError.MissingFields)
        val user = username.trim().lowercase()
        mutable.update { it.copy(username = user, deviceName = deviceName) }
        account.signIn(state.value.server, user, password, deviceName.trim().ifEmpty { null })
        download(firstRun = true)
    }

    fun retryDownload() = act { download(state.value.firstRun) }

    fun prepare(preparation: Preparation) = act {
        sync.prepare(preparation)
        done(refresh = false)
    }

    fun skipPrepare() = done(refresh = false)

    fun changeServer() = mutable.update { it.copy(step = Step.Server, error = null, expired = false) }

    private suspend fun goToSetupOrLogin(server: String) {
        val step = if (account.setupRequired(server)) Step.Setup else Step.Login
        mutable.update { it.copy(step = step) }
    }

    private suspend fun signedOut(signedOut: AccountState.SignedOut) {
        val server = signedOut.server
        mutable.update {
            it.copy(server = server.orEmpty(), username = signedOut.username.orEmpty(), expired = signedOut.expired, error = null)
        }
        if (server == null) {
            mutable.update { it.copy(step = Step.Server) }
            return
        }
        // Numa casa já conhecida, só falta saber se ainda é preciso criar o primeiro utilizador.
        try {
            goToSetupOrLogin(server)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            mutable.update { it.copy(step = if (it.askServer) Step.Server else Step.Login, error = e.toStartError()) }
        }
    }

    private suspend fun download(firstRun: Boolean) {
        mutable.update { it.copy(step = Step.Downloading, firstRun = firstRun, error = null) }
        val house = sync.pull()
        if (firstRun && sync.isEmpty(house)) {
            mutable.update { it.copy(step = Step.Prepare, suggestCategories = house.categories.isEmpty()) }
        } else {
            done(refresh = false)
        }
    }

    /** A app. Ao arrancar com uma sessão guardada, sincroniza em segundo plano; sem rede, fica o que está guardado. */
    private fun done(refresh: Boolean) {
        mutable.update { it.copy(step = Step.Done, busy = false, error = null, expired = false) }
        if (refresh) runner.request()
    }

    /** Uma ação de cada vez: enquanto corre, os botões ficam desligados, e um erro fica no ecrã. */
    private fun act(block: suspend () -> Unit) {
        if (state.value.busy) return
        mutable.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val error = e.toStartError()
                // Alguém já criou o primeiro utilizador: resta entrar.
                val step = if (error == StartError.Api("setup_done")) Step.Login else state.value.step
                mutable.update { it.copy(error = error, step = step) }
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }
}

private fun Exception.toStartError(): StartError = when (this) {
    is StartFailure -> error
    is InvalidServer -> if (reason == InvalidServer.Reason.NotHttps) StartError.NotHttps else StartError.NotUrl
    is NetworkFailure -> StartError.Network
    is ApiFailure -> if (status == 429) StartError.TooManyAttempts else StartError.Api(code)
    else -> StartError.Api(this::class.simpleName ?: "unknown")
}
