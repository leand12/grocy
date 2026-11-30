package io.github.leand12.grocy.client.settings

import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.AccountState
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.settings
import io.github.leand12.grocy.client.resources.settings_device
import io.github.leand12.grocy.client.resources.settings_house
import io.github.leand12.grocy.client.resources.settings_web_session
import io.github.leand12.grocy.client.resources.settings_you
import io.github.leand12.grocy.client.resources.sign_out
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Por agora só quem entrou, em que casa e "Terminar sessão"; as definições da casa entram com o "Hoje". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val account = koinInject<Account>()
    val state by account.current.collectAsStateWithLifecycle()
    val signedIn = state as? AccountState.SignedIn ?: return
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.settings)) },
                navigationIcon = {
                    IconButton(onBack) { Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.back)) }
                },
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Section(Res.string.settings_you)
            ListItem(headlineContent = { Text(signedIn.user.displayName) }, supportingContent = { Text(signedIn.user.username) })
            Section(Res.string.settings_house)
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
