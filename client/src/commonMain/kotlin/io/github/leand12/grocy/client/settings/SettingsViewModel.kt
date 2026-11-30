package io.github.leand12.grocy.client.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.HouseSettings
import io.github.leand12.grocy.client.data.HouseStore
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

data class SettingsUi(val dueSoonDays: Int = DEFAULT_DUE_SOON_DAYS, val online: Boolean = true)

/** As definições da casa: por agora, os dias de aviso das validades (docs/fluxos.md, percurso 4). */
class SettingsViewModel(store: HouseStore, private val settings: HouseSettings, connectivity: Connectivity) : ViewModel() {
    /** O valor que se está a gravar; enquanto o servidor não o confirma, é este que se mostra. */
    private val editing = MutableStateFlow<Int?>(null)
    private var saving: Job? = null
    private val failures = Channel<Unit>(Channel.CONFLATED)
    val saveFailed = failures.receiveAsFlow()

    val state: StateFlow<SettingsUi> = combine(store.house, editing, connectivity.online) { house, editing, online ->
        SettingsUi(editing ?: house?.settings?.dueSoonDays ?: DEFAULT_DUE_SOON_DAYS, online)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUi())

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
}
