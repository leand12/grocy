package io.github.leand12.grocy.client.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.AccountState
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_remove
import io.github.leand12.grocy.client.resources.settings
import io.github.leand12.grocy.client.resources.settings_device
import io.github.leand12.grocy.client.resources.settings_due_soon
import io.github.leand12.grocy.client.resources.settings_due_soon_days
import io.github.leand12.grocy.client.resources.settings_fewer_days
import io.github.leand12.grocy.client.resources.settings_house
import io.github.leand12.grocy.client.resources.settings_more_days
import io.github.leand12.grocy.client.resources.settings_needs_network
import io.github.leand12.grocy.client.resources.settings_save_failed
import io.github.leand12.grocy.client.resources.settings_web_session
import io.github.leand12.grocy.client.resources.settings_you
import io.github.leand12.grocy.client.resources.sign_out
import io.github.leand12.grocy.settings.DUE_SOON_DAYS_RANGE
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** Quem entrou, as definições da casa, o servidor e "Terminar sessão". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = koinViewModel()) {
    val account = koinInject<Account>()
    val accountState by account.current.collectAsStateWithLifecycle()
    val signedIn = accountState as? AccountState.SignedIn ?: return
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { vm.saveFailed.collect { snackbar.showSnackbar(getString(Res.string.settings_save_failed)) } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.settings)) },
                navigationIcon = {
                    IconButton(onBack) { Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.back)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Section(Res.string.settings_you)
            ListItem(headlineContent = { Text(signedIn.user.displayName) }, supportingContent = { Text(signedIn.user.username) })
            Section(Res.string.settings_house)
            ListItem(
                headlineContent = { Text(stringResource(Res.string.settings_due_soon)) },
                supportingContent = {
                    val days = pluralStringResource(Res.plurals.settings_due_soon_days, state.dueSoonDays, state.dueSoonDays)
                    Text(if (state.online) days else "$days · ${stringResource(Res.string.settings_needs_network)}")
                },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedIconButton(
                            { vm.changeDueSoonDays(-1) },
                            enabled = state.online && state.dueSoonDays > DUE_SOON_DAYS_RANGE.first,
                        ) { Icon(painterResource(Res.drawable.ic_remove), stringResource(Res.string.settings_fewer_days)) }
                        OutlinedIconButton(
                            { vm.changeDueSoonDays(1) },
                            enabled = state.online && state.dueSoonDays < DUE_SOON_DAYS_RANGE.last,
                        ) { Icon(painterResource(Res.drawable.ic_add), stringResource(Res.string.settings_more_days)) }
                    }
                },
            )
            ListItem(headlineContent = { Text(signedIn.server.substringAfter("://")) })
            Section(Res.string.settings_device)
            ListItem(headlineContent = { Text(account.deviceName ?: stringResource(Res.string.settings_web_session)) })
            OutlinedButton({ scope.launch { account.signOut() } }, Modifier.padding(16.dp)) { Text(stringResource(Res.string.sign_out)) }
        }
    }
}

@Composable
private fun Section(title: StringResource) {
    Text(
        stringResource(title),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}
