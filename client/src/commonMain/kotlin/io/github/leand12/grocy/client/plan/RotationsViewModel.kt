package io.github.leand12.grocy.client.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.Plan
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.plan_save_failed
import io.github.leand12.grocy.client.resources.rotation_overlap
import io.github.leand12.grocy.client.resources.rotation_weeks_in_use
import io.github.leand12.grocy.plan.RotationInput
import io.github.leand12.grocy.plan.RotationSummaryDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource

@Serializable
data object RotationsRoute

/** Uma rotação, aberta na semana [week] (0 é a A) e no dia [weekday] (1 é segunda). */
@Serializable
data class RotationRoute(val id: String, val week: Int = 0, val weekday: Int = 1)

data class RotationsUi(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val online: Boolean = true,
    val rotations: List<RotationSummaryDto> = emptyList(),
    val busy: Boolean = false,
)

sealed interface RotationsEvent {
    data class Created(val id: String, val name: String) : RotationsEvent
    data class Failed(val message: StringResource) : RotationsEvent
}

/** As mensagens dos erros das rotações (docs/plano.md, Erros). */
internal fun rotationError(e: Exception): StringResource = when ((e as? ApiFailure)?.code) {
    "rotation_overlap" -> Res.string.rotation_overlap
    "rotation_weeks_in_use" -> Res.string.rotation_weeks_in_use
    else -> Res.string.plan_save_failed
}

/** As rotações (docs/plano.md, Rotações): uma nova fecha a que estava ativa sem fim. */
class RotationsViewModel(private val plan: Plan, connectivity: Connectivity) : ViewModel() {
    private val loaded = MutableStateFlow(RotationsUi())
    private val eventChannel = Channel<RotationsEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    val state: StateFlow<RotationsUi> = combine(loaded, connectivity.online) { loaded, online -> loaded.copy(online = online) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RotationsUi())

    fun load() {
        viewModelScope.launch {
            loaded.value = try {
                loaded.value.copy(loading = false, failed = false, rotations = plan.rotations())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                loaded.value.copy(loading = false, failed = true)
            }
        }
    }

    fun create(input: RotationInput) {
        if (loaded.value.busy) return
        loaded.value = loaded.value.copy(busy = true)
        viewModelScope.launch {
            val event = try {
                plan.createRotation(input).let { RotationsEvent.Created(it.id, it.name) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RotationsEvent.Failed(rotationError(e))
            }
            loaded.value = loaded.value.copy(busy = false)
            eventChannel.send(event)
            load()
        }
    }
}
