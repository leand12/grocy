package io.github.leand12.grocy.client.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.auth.TokenDto
import io.github.leand12.grocy.auth.UserDto
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.Devices
import io.github.leand12.grocy.client.data.HouseSettings
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.People
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.devices_revoked
import io.github.leand12.grocy.client.resources.error_cannot_disable_self
import io.github.leand12.grocy.client.resources.error_invalid_username
import io.github.leand12.grocy.client.resources.error_person_display_name
import io.github.leand12.grocy.client.resources.error_username_taken
import io.github.leand12.grocy.client.resources.error_weak_password
import io.github.leand12.grocy.client.resources.error_wrong_password
import io.github.leand12.grocy.client.resources.password_changed
import io.github.leand12.grocy.client.resources.people_created
import io.github.leand12.grocy.client.resources.people_disabled_done
import io.github.leand12.grocy.client.resources.people_enabled_done
import io.github.leand12.grocy.client.resources.stock_failed
import io.github.leand12.grocy.settings.DEFAULT_DUE_SOON_DAYS
import io.github.leand12.grocy.settings.DUE_SOON_DAYS_RANGE
import io.github.leand12.grocy.settings.SettingsDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Duration.Companion.milliseconds

/**
 * [people] e [devices] null enquanto não se leram; [sheetError] é o erro do formulário aberto (pessoa
 * nova ou password).
 */
data class SettingsUi(
    val dueSoonDays: Int = DEFAULT_DUE_SOON_DAYS,
    val online: Boolean = true,
    val people: List<UserDto>? = null,
    val peopleFailed: Boolean = false,
    val devices: List<TokenDto>? = null,
    val devicesFailed: Boolean = false,
    val sheetError: StringResource? = null,
    val busy: Boolean = false,
)

/** O que vem do servidor e só se vê com rede. */
private data class Remote(val people: List<UserDto>?, val peopleFailed: Boolean, val devices: List<TokenDto>?, val devicesFailed: Boolean)

sealed interface SettingsEvent {
    /** [name] entra na mensagem: "Conta criada para Ana." */
    data class Message(val message: StringResource, val name: String? = null) : SettingsEvent

    /** O formulário aberto gravou-se e pode fechar. */
    data object SheetDone : SettingsEvent
}

/**
 * As definições (docs/fluxos.md, percursos 4 e 7): os dias de aviso das validades, as pessoas da casa,
 * a password de quem entrou e os dispositivos dela. As pessoas e os dispositivos não ficam no telemóvel,
 * por isso precisam de rede.
 */
class SettingsViewModel(
    store: HouseStore,
    private val settings: HouseSettings,
    private val people: People,
    private val devices: Devices,
    private val connectivity: Connectivity,
) : ViewModel() {
    /** O valor que se está a gravar; enquanto o servidor não o confirma, é este que se mostra. */
    private val editing = MutableStateFlow<Int?>(null)
    private var saving: Job? = null
    private val failures = Channel<Unit>(Channel.CONFLATED)
    val saveFailed = failures.receiveAsFlow()
    private val users = MutableStateFlow<List<UserDto>?>(null)
    private val usersFailed = MutableStateFlow(false)
    private val tokens = MutableStateFlow<List<TokenDto>?>(null)
    private val tokensFailed = MutableStateFlow(false)
    private val sheetError = MutableStateFlow<StringResource?>(null)
    private val busyState = MutableStateFlow(false)

    /** Um pedido a correr, lido sem atraso: as perguntas que o mandaram fecham quando acaba (docs/fluxos.md, Esperar pela rede). */
    val busy: StateFlow<Boolean> = busyState.asStateFlow()
    private val eventChannel = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    val state: StateFlow<SettingsUi> = combine(
        combine(store.house, editing) { house, editing -> editing ?: house?.settings?.dueSoonDays ?: DEFAULT_DUE_SOON_DAYS },
        connectivity.online,
        combine(users, usersFailed, tokens, tokensFailed, ::Remote),
        sheetError,
        busy,
    ) { days, online, remote, sheetError, busy ->
        SettingsUi(days, online, remote.people, remote.peopleFailed, remote.devices, remote.devicesFailed, sheetError, busy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUi())

    init {
        viewModelScope.launch {
            connectivity.online.collect {
                if (it) {
                    loadPeople()
                    loadDevices()
                }
            }
        }
    }

    fun changeDueSoonDays(delta: Int) {
        val next = (state.value.dueSoonDays + delta).coerceIn(DUE_SOON_DAYS_RANGE)
        editing.value = next
        saving?.cancel()
        saving = viewModelScope.launch {
            // Vários toques seguidos gravam uma só vez.
            delay(500.milliseconds)
            try {
                settings.save(SettingsDto(next))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failures.send(Unit)
            }
            editing.value = null
        }
    }

    fun loadPeople() {
        usersFailed.value = false
        viewModelScope.launch {
            try {
                users.value = people.list()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                usersFailed.value = users.value == null
            }
        }
    }

    fun loadDevices() {
        tokensFailed.value = false
        viewModelScope.launch {
            try {
                tokens.value = devices.list()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                tokensFailed.value = tokens.value == null
            }
        }
    }

    /** Termina a sessão noutro dispositivo ou browser; a deste termina-se com "Terminar sessão". */
    fun revoke(token: TokenDto) {
        if (busyState.value || token.current) return
        busyState.value = true
        viewModelScope.launch {
            val event = try {
                try {
                    devices.revoke(token.id)
                } catch (e: ApiFailure) {
                    // Já tinha terminado (expirou, ou terminou-se noutro sítio): a lista é que estava velha.
                    if (e.code != "token_not_found") throw e
                }
                tokens.update { list -> list?.filterNot { it.id == token.id } }
                SettingsEvent.Message(Res.string.devices_revoked)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                SettingsEvent.Message(Res.string.stock_failed)
            } finally {
                busyState.value = false
            }
            eventChannel.send(event)
        }
    }

    /** Ao abrir um formulário, o erro do anterior não fica. */
    fun clearSheetError() {
        sheetError.value = null
    }

    fun addPerson(username: String, displayName: String, password: String) = sheet {
        val user = people.create(username, displayName, password)
        users.value = people.list()
        SettingsEvent.Message(Res.string.people_created, user.displayName)
    }

    fun changePassword(current: String, new: String) = sheet {
        people.changePassword(current, new)
        // As outras sessões terminaram: a lista dos dispositivos fica só com esta.
        tokens.update { list -> list?.filter { it.current } }
        SettingsEvent.Message(Res.string.password_changed)
    }

    /** Desativar termina as sessões da pessoa; reativá-la obriga-a a entrar outra vez. */
    fun setDisabled(user: UserDto, disabled: Boolean) {
        if (busyState.value) return
        busyState.value = true
        viewModelScope.launch {
            val event = try {
                val changed = people.setDisabled(user.id, disabled)
                users.update { list -> list?.map { if (it.id == changed.id) changed else it } }
                SettingsEvent.Message(if (disabled) Res.string.people_disabled_done else Res.string.people_enabled_done, changed.displayName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SettingsEvent.Message(peopleError(e))
            } finally {
                busyState.value = false
            }
            eventChannel.send(event)
        }
    }

    /** Um formulário: o erro fica nele, para se corrigir sem escrever tudo outra vez. */
    private fun sheet(block: suspend () -> SettingsEvent) {
        if (busyState.value) return
        busyState.value = true
        sheetError.value = null
        viewModelScope.launch {
            try {
                val event = block()
                eventChannel.send(SettingsEvent.SheetDone)
                eventChannel.send(event)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sheetError.value = peopleError(e)
            } finally {
                busyState.value = false
            }
        }
    }

    private fun peopleError(e: Exception): StringResource = when ((e as? ApiFailure)?.code) {
        "weak_password" -> Res.string.error_weak_password
        "invalid_username" -> Res.string.error_invalid_username
        "invalid_display_name" -> Res.string.error_person_display_name
        "username_taken" -> Res.string.error_username_taken
        "wrong_password" -> Res.string.error_wrong_password
        "cannot_disable_self" -> Res.string.error_cannot_disable_self
        else -> Res.string.stock_failed
    }
}
