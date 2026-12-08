package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.auth.DeviceLoginRequest
import io.github.leand12.grocy.auth.SetupRequest
import io.github.leand12.grocy.auth.UserDto
import io.github.leand12.grocy.auth.WebLoginRequest
import io.ktor.client.HttpClient
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.bearerAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

/** O telemóvel entra com um token por dispositivo; a web, com o cookie da sessão (docs/autenticacao.md, Tokens). */
sealed interface ClientKind {
    /** [allowHttp] só nas versões de desenvolvimento: o token não expira, por isso não pode passar em claro. */
    data class Device(val name: String, val allowHttp: Boolean) : ClientKind

    /** A app web vem do próprio servidor, por isso o servidor é a origem da página. */
    data class Web(val origin: String) : ClientKind
}

/** A sessão guardada no telemóvel. Sem [token], o servidor e o utilizador servem para preencher a entrada. */
@Serializable
data class StoredSession(val server: String, val user: UserDto, val token: String? = null, val tokenId: String? = null)

interface SessionStorage {
    suspend fun load(): StoredSession?

    suspend fun save(session: StoredSession)
}

/** Na web e nos testes: o cookie é que mantém a sessão, e não há nada para guardar. */
class MemorySessionStorage : SessionStorage {
    private var session: StoredSession? = null

    override suspend fun load() = session

    override suspend fun save(session: StoredSession) {
        this.session = session
    }
}

sealed interface AccountState {
    data object Loading : AccountState

    /** [server] e [username] preenchem o ecrã de entrada; [expired] diz que o servidor recusou o token. */
    data class SignedOut(val server: String?, val username: String?, val expired: Boolean = false) : AccountState

    data class SignedIn(val server: String, val user: UserDto) : AccountState
}

/** O endereço não serve: não é um URL, ou é HTTP numa versão normal da app. */
class InvalidServer(val reason: Reason) : Exception(reason.name) {
    enum class Reason { NotUrl, NotHttps }
}

/**
 * A ligação a uma casa: o servidor, quem entrou e, no telemóvel, o token. As regras estão em
 * docs/fluxos.md (Primeira utilização).
 */
class Account(
    http: HttpClient,
    private val kind: ClientKind,
    private val storage: SessionStorage,
    private val store: HouseStore,
) {
    private val http = Api.client(http)

    private val state = MutableStateFlow<AccountState>(AccountState.Loading)
    val current: StateFlow<AccountState> = state.asStateFlow()

    private var session: StoredSession? = null

    /**
     * Para as imagens (o Coil): o mesmo cliente, com o token nos pedidos para a casa onde se entrou e
     * só nesses. Na web vai o cookie, porque a app está na mesma origem (docs/imagens.md).
     */
    val imageHttp: HttpClient = http.config {
        install(
            createClientPlugin("SessionToken") {
                onRequest { request, _ ->
                    val server = (state.value as? AccountState.SignedIn)?.server ?: return@onRequest
                    val token = session?.token ?: return@onRequest
                    if (request.url.buildString().startsWith("$server/")) request.bearerAuth(token)
                }
            },
        )
    }

    val isWeb: Boolean get() = kind is ClientKind.Web

    /** O nome com que este telemóvel aparece na lista de dispositivos. */
    val deviceName: String? get() = (kind as? ClientKind.Device)?.name

    /** O id do token deste telemóvel, que é o nó do HLC (docs/lista-de-compras.md, HLC). Na web não há. */
    val tokenId: String? get() = session?.tokenId

    /** Quem entrou, ou null. */
    val userId: String? get() = (state.value as? AccountState.SignedIn)?.user?.id

    /** O endereço de uma imagem da casa onde se entrou, que não muda: o mesmo id é sempre o mesmo ficheiro. */
    fun imageUrl(id: String): String = "${currentServer()}/api/v1/images/$id"

    /** A API da casa onde se entrou ou, antes disso, a de [server]. */
    fun api(server: String = currentServer()): Api = Api(http, server) { session?.token }

    suspend fun restore() {
        state.value = when (kind) {
            is ClientKind.Device -> {
                val saved = storage.load().also { session = it }
                if (saved?.token != null) AccountState.SignedIn(saved.server, saved.user) else AccountState.SignedOut(saved?.server, saved?.user?.username)
            }
            // Na web, quem decide é o cookie: se o servidor o aceita, já se entrou.
            is ClientKind.Web -> try {
                AccountState.SignedIn(kind.origin, api(kind.origin).me().user)
            } catch (_: SessionExpired) {
                AccountState.SignedOut(kind.origin, null)
            } catch (_: NetworkFailure) {
                AccountState.SignedOut(kind.origin, null)
            }
        }
    }

    /** Lê a sessão guardada, se ainda não foi lida: por exemplo, quando o WorkManager acorda a app fechada. */
    suspend fun ensureRestored() {
        if (state.value == AccountState.Loading) restore()
    }

    /** Tira os espaços e a barra final; aceita só HTTPS, a não ser numa versão de desenvolvimento. */
    fun checkServer(input: String): String {
        val server = input.trim().trimEnd('/')
        val match = Regex("""^(https?)://[^\s/?#]+(:\d+)?(/[^\s?#]*)?$""").find(server) ?: throw InvalidServer(InvalidServer.Reason.NotUrl)
        val allowHttp = (kind as? ClientKind.Device)?.allowHttp ?: false
        if (match.groupValues[1] == "http" && !allowHttp) throw InvalidServer(InvalidServer.Reason.NotHttps)
        return server
    }

    suspend fun setupRequired(server: String): Boolean = api(server).setupStatus().required

    /** Cria o primeiro utilizador com o código dos logs e entra logo a seguir. */
    suspend fun setup(server: String, code: String, username: String, displayName: String, password: String) {
        api(server).setup(SetupRequest(code, username, displayName, password))
        signIn(server, username, password)
    }

    /** [deviceName] substitui o nome do telemóvel que vem de [ClientKind.Device]; na web não conta. */
    suspend fun signIn(server: String, username: String, password: String, deviceName: String? = null) {
        state.value = when (kind) {
            is ClientKind.Device -> {
                val response = api(server).deviceLogin(DeviceLoginRequest(username, password, deviceName ?: kind.name))
                // Outra casa: o que estava guardado é da anterior.
                if (session != null && session?.server != server) store.clear()
                session = StoredSession(server, response.user, response.token, response.tokenId).also { storage.save(it) }
                AccountState.SignedIn(server, response.user)
            }
            is ClientKind.Web -> AccountState.SignedIn(server, api(server).webLogin(WebLoginRequest(username, password)).user)
        }
    }

    /** O servidor recusou o token: volta-se ao ecrã de entrada sem apagar nada, nem o que falta enviar. */
    suspend fun expire() = forget(expired = true)

    /** Termina a sessão neste dispositivo. A casa fica guardada; ao entrar noutro servidor é que se apaga. */
    suspend fun signOut() {
        try {
            api().logout()
        } catch (_: Exception) {
            // Sem rede ou com o token já revogado, a sessão termina na mesma deste lado.
        }
        forget(expired = false)
    }

    private suspend fun forget(expired: Boolean) {
        val signedIn = state.value as? AccountState.SignedIn
        session = session?.copy(token = null, tokenId = null)?.also { storage.save(it) }
        state.value = AccountState.SignedOut(signedIn?.server ?: session?.server, signedIn?.user?.username, expired)
    }

    private fun currentServer(): String = when (val s = state.value) {
        is AccountState.SignedIn -> s.server
        else -> (kind as? ClientKind.Web)?.origin ?: session?.server ?: error("Ainda não há servidor")
    }
}
