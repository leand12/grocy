package io.github.leand12.grocy.client.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.data.isActiveOn
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_calendar_view_week
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.plan_failed
import io.github.leand12.grocy.client.resources.plan_needs_network_text
import io.github.leand12.grocy.client.resources.plan_needs_network_title
import io.github.leand12.grocy.client.resources.plan_rotations
import io.github.leand12.grocy.client.resources.retry
import io.github.leand12.grocy.client.resources.rotation_active
import io.github.leand12.grocy.client.resources.rotation_created
import io.github.leand12.grocy.client.resources.rotation_new
import io.github.leand12.grocy.client.resources.rotation_since
import io.github.leand12.grocy.client.resources.rotation_until
import io.github.leand12.grocy.client.resources.rotation_weeks
import io.github.leand12.grocy.client.resources.rotations_empty_text
import io.github.leand12.grocy.client.resources.rotations_empty_title
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.FAB_CLEARANCE
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.dateText
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.plan.RotationSummaryDto
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** As rotações (docs/plano.md, Rotações): tocar numa abre-a; uma nova abre logo, para a preencher. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RotationsScreen(onBack: () -> Unit, onRotation: (RotationRoute) -> Unit, vm: RotationsViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val messages = LocalMessages.current
    val snackbar = messages.host
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.load() }
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is RotationsEvent.Created -> {
                    creating = false
                    messages.show(getString(Res.string.rotation_created, event.name))
                    onRotation(RotationRoute(event.id))
                }
                is RotationsEvent.Failed -> snackbar.showSnackbar(getString(event.message))
            }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.plan_rotations)) },
                navigationIcon = { IconButton(onBack) { Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.back)) } },
            )
        },
        floatingActionButton = {
            if (state.online) {
                ExtendedFloatingActionButton(
                    onClick = { creating = true },
                    icon = { Icon(painterResource(Res.drawable.ic_add), null) },
                    text = { Text(stringResource(Res.string.rotation_new)) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        ReadableList(Modifier.fillMaxSize().padding(padding), bottom = FAB_CLEARANCE) {
            when {
                !state.online -> item {
                    EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.plan_needs_network_title), stringResource(Res.string.plan_needs_network_text))
                }
                state.failed -> item {
                    EmptyState(Res.drawable.ic_cloud_off, stringResource(Res.string.plan_failed)) { Button(vm::load) { Text(stringResource(Res.string.retry)) } }
                }
                state.loading -> Unit
                state.rotations.isEmpty() -> item {
                    EmptyState(Res.drawable.ic_calendar_view_week, stringResource(Res.string.rotations_empty_title), stringResource(Res.string.rotations_empty_text))
                }
                else -> items(state.rotations, key = { it.id }) { rotation -> RotationLine(rotation) { onRotation(RotationRoute(rotation.id)) } }
            }
        }
    }
    if (creating) RotationFormSheet(null, state.busy, onSave = vm::create, onDismiss = { creating = false })
}

@Composable
private fun RotationLine(rotation: RotationSummaryDto, onClick: () -> Unit) {
    val details = listOfNotNull(
        pluralStringResource(Res.plurals.rotation_weeks, rotation.weekCount, rotation.weekCount),
        stringResource(Res.string.rotation_since, dateText(rotation.startsOn)),
        // O fim é exclusivo: mostra-se o último dia.
        rotation.endsOn?.let { stringResource(Res.string.rotation_until, dateText(LocalDate.parse(it).minus(DatePeriod(days = 1)).toString())) },
    )
    ListItem(
        headlineContent = { Text(rotation.name) },
        supportingContent = { Text(details.joinToString(" · ")) },
        trailingContent = if (rotation.isActiveOn(today())) {
            { Tag(stringResource(Res.string.rotation_active), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) }
        } else {
            null
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
