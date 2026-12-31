package io.github.leand12.grocy.client.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.auth.TokenDto
import io.github.leand12.grocy.auth.UserDto
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.AccountState
import io.github.leand12.grocy.client.data.browserOf
import io.github.leand12.grocy.client.data.lastUsed
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.devices_browser
import io.github.leand12.grocy.client.resources.devices_browser_on
import io.github.leand12.grocy.client.resources.devices_failed
import io.github.leand12.grocy.client.resources.devices_needs_network
import io.github.leand12.grocy.client.resources.devices_phone
import io.github.leand12.grocy.client.resources.devices_revoke_text
import io.github.leand12.grocy.client.resources.devices_revoke_title
import io.github.leand12.grocy.client.resources.devices_since
import io.github.leand12.grocy.client.resources.devices_this
import io.github.leand12.grocy.client.resources.devices_used_on
import io.github.leand12.grocy.client.resources.devices_used_today
import io.github.leand12.grocy.client.resources.devices_used_yesterday
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_computer
import io.github.leand12.grocy.client.resources.ic_key
import io.github.leand12.grocy.client.resources.ic_remove
import io.github.leand12.grocy.client.resources.ic_smartphone
import io.github.leand12.grocy.client.resources.password_change
import io.github.leand12.grocy.client.resources.password_change_text
import io.github.leand12.grocy.client.resources.password_current
import io.github.leand12.grocy.client.resources.password_new
import io.github.leand12.grocy.client.resources.people_add
import io.github.leand12.grocy.client.resources.people_disable
import io.github.leand12.grocy.client.resources.people_disable_text
import io.github.leand12.grocy.client.resources.people_disable_title
import io.github.leand12.grocy.client.resources.people_disabled_tag
import io.github.leand12.grocy.client.resources.people_display_name
import io.github.leand12.grocy.client.resources.people_enable
import io.github.leand12.grocy.client.resources.people_enable_text
import io.github.leand12.grocy.client.resources.people_enable_title
import io.github.leand12.grocy.client.resources.people_failed
import io.github.leand12.grocy.client.resources.people_needs_network
import io.github.leand12.grocy.client.resources.people_new_text
import io.github.leand12.grocy.client.resources.people_new_title
import io.github.leand12.grocy.client.resources.people_password
import io.github.leand12.grocy.client.resources.people_you
import io.github.leand12.grocy.client.resources.retry
import io.github.leand12.grocy.client.resources.save
import io.github.leand12.grocy.client.resources.settings
import io.github.leand12.grocy.client.resources.settings_device
import io.github.leand12.grocy.client.resources.settings_due_soon
import io.github.leand12.grocy.client.resources.settings_due_soon_days
import io.github.leand12.grocy.client.resources.settings_fewer_days
import io.github.leand12.grocy.client.resources.settings_house
import io.github.leand12.grocy.client.resources.settings_more_days
import io.github.leand12.grocy.client.resources.settings_needs_network
import io.github.leand12.grocy.client.resources.settings_people
import io.github.leand12.grocy.client.resources.settings_save_failed
import io.github.leand12.grocy.client.resources.settings_web_session
import io.github.leand12.grocy.client.resources.settings_you
import io.github.leand12.grocy.client.resources.setup_password_help
import io.github.leand12.grocy.client.resources.setup_username
import io.github.leand12.grocy.client.resources.setup_username_help
import io.github.leand12.grocy.client.resources.sign_out
import io.github.leand12.grocy.client.stock.SheetColumn
import io.github.leand12.grocy.client.stock.rememberFullSheetState
import io.github.leand12.grocy.client.ui.BusyButton
import io.github.leand12.grocy.client.ui.BusyContent
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.dateText
import io.github.leand12.grocy.client.ui.rememberCloseWhenDone
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.settings.DUE_SOON_DAYS_RANGE
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Instant

/** Os formulários ficam estreitos num ecrã largo: lê-se melhor. */
private val FORM_WIDTH = 720.dp

/**
 * Quem entrou e a password, as definições da casa, as pessoas da casa, o servidor, os dispositivos e
 * "Terminar sessão"
 * (docs/fluxos.md, percursos 4 e 7).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = koinViewModel()) {
    val account = koinInject<Account>()
    val accountState by account.current.collectAsStateWithLifecycle()
    val signedIn = accountState as? AccountState.SignedIn ?: return
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalMessages.current.host
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var changingPassword by remember { mutableStateOf(false) }
    var toggling by remember { mutableStateOf<UserDto?>(null) }
    var revoking by remember { mutableStateOf<TokenDto?>(null) }
    // As perguntas ficam abertas, com a roda no botão, até o pedido acabar (docs/fluxos.md, Esperar pela rede).
    val closeWhenDone = rememberCloseWhenDone(vm.busy)
    var signingOut by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.saveFailed.collect { snackbar.showSnackbar(getString(Res.string.settings_save_failed)) } }
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                SettingsEvent.SheetDone -> {
                    adding = false
                    changingPassword = false
                }
                is SettingsEvent.Message -> snackbar.showSnackbar(event.name?.let { getString(event.message, it) } ?: getString(event.message))
            }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.settings)) },
                navigationIcon = {
                    IconAction(Res.drawable.ic_arrow_back, Res.string.back, onBack)
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = FORM_WIDTH).fillMaxWidth()) {
                Section(Res.string.settings_you)
                ListRow(supportingContent = { Text(signedIn.user.username) }) { Text(signedIn.user.displayName) }
                ListRow(
                    leadingContent = { Icon(painterResource(Res.drawable.ic_key), null) },
                    modifier = Modifier.clickable(enabled = state.online) {
                        vm.clearSheetError()
                        changingPassword = true
                    },
                ) { Text(stringResource(Res.string.password_change)) }
                Section(Res.string.settings_house)
                ListRow(
                    supportingContent = {
                        val days = pluralStringResource(Res.plurals.settings_due_soon_days, state.dueSoonDays, state.dueSoonDays)
                        Text(if (state.online) days else "$days · ${stringResource(Res.string.settings_needs_network)}")
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconAction(
                                Res.drawable.ic_remove, Res.string.settings_fewer_days, { vm.changeDueSoonDays(-1) },
                                enabled = state.online && state.dueSoonDays > DUE_SOON_DAYS_RANGE.first,
                                outlined = true,
                            )
                            IconAction(
                                Res.drawable.ic_add, Res.string.settings_more_days, { vm.changeDueSoonDays(1) },
                                enabled = state.online && state.dueSoonDays < DUE_SOON_DAYS_RANGE.last,
                                outlined = true,
                            )
                        }
                    },
                ) { Text(stringResource(Res.string.settings_due_soon)) }
                ListRow { Text(signedIn.server.substringAfter("://")) }
                Section(Res.string.settings_people)
                People(state, signedIn.user.id, onToggle = { toggling = it }, onAdd = {
                    vm.clearSheetError()
                    adding = true
                }, onRetry = vm::loadPeople)
                Section(Res.string.settings_device)
                Devices(state, onRevoke = { revoking = it }, onRetry = vm::loadDevices)
                if (account.deviceName == null) Note(stringResource(Res.string.settings_web_session))
                // Terminar a sessão avisa o servidor antes de esquecer o token, por isso espera pela rede.
                OutlinedButton({
                    signingOut = true
                    scope.launch {
                        try {
                            account.signOut()
                        } finally {
                            signingOut = false
                        }
                    }
                }, Modifier.padding(16.dp), enabled = !signingOut) { BusyContent(signingOut) { Text(stringResource(Res.string.sign_out)) } }
            }
        }
    }

    if (adding) NewPersonSheet(state, onDismiss = { adding = false }, onSave = vm::addPerson)
    if (changingPassword) PasswordSheet(state, onDismiss = { changingPassword = false }, onSave = vm::changePassword)
    toggling?.let { user ->
        val disable = !user.disabled
        // Desativar termina as sessões da pessoa em todos os dispositivos: pergunta-se antes.
        AlertDialog(
            onDismissRequest = { closeWhenDone { toggling = null } },
            title = { Text(stringResource(if (disable) Res.string.people_disable_title else Res.string.people_enable_title, user.displayName)) },
            text = { Text(stringResource(if (disable) Res.string.people_disable_text else Res.string.people_enable_text)) },
            confirmButton = {
                TextButton({
                    vm.setDisabled(user, disable)
                    closeWhenDone { toggling = null }
                }, enabled = !state.busy) { BusyContent(state.busy) { Text(stringResource(if (disable) Res.string.people_disable else Res.string.people_enable)) } }
            },
            dismissButton = { TextButton({ toggling = null }, enabled = !state.busy) { Text(stringResource(Res.string.cancel)) } },
        )
    }
    revoking?.let { token ->
        AlertDialog(
            onDismissRequest = { closeWhenDone { revoking = null } },
            title = { Text(stringResource(Res.string.devices_revoke_title, deviceLabel(token))) },
            text = { Text(stringResource(Res.string.devices_revoke_text)) },
            confirmButton = {
                TextButton({
                    vm.revoke(token)
                    closeWhenDone { revoking = null }
                }, enabled = !state.busy) { BusyContent(state.busy) { Text(stringResource(Res.string.sign_out)) } }
            },
            dismissButton = { TextButton({ revoking = null }, enabled = !state.busy) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}

/**
 * Onde a conta está aberta: este primeiro, e os outros do usado há menos tempo para o usado há mais.
 * Tocar noutro termina a sessão lá; a deste termina-se com o botão por baixo.
 */
@Composable
private fun Devices(state: SettingsUi, onRevoke: (TokenDto) -> Unit, onRetry: () -> Unit) {
    val devices = state.devices
    when {
        !state.online -> Note(stringResource(Res.string.devices_needs_network))
        state.devicesFailed -> Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.devices_failed), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onRetry) { Text(stringResource(Res.string.retry)) }
        }
        devices == null -> Unit
        else -> devices.forEach { token ->
            val kind = stringResource(if (token.kind == "device") Res.string.devices_phone else Res.string.devices_browser)
            ListRow(
                supportingContent = { Text("$kind · ${if (token.current) since(token) else lastUsed(token)}") },
                leadingContent = { Icon(painterResource(if (token.kind == "device") Res.drawable.ic_smartphone else Res.drawable.ic_computer), null) },
                trailingContent = if (token.current) {
                    { Tag(stringResource(Res.string.devices_this), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) }
                } else {
                    null
                },
                modifier = Modifier.clickable(enabled = !token.current && !state.busy) { onRevoke(token) },
            ) { Text(deviceLabel(token), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** O nome dado no login ("Pixel 8a"), ou, numa sessão web, o browser e o sistema tirados do User-Agent. */
@Composable
private fun deviceLabel(token: TokenDto): String {
    if (token.kind == "device") return token.name
    // Desmontar em variáveis locais deixa o Kotlin saber que não são null depois do teste.
    val (name, system) = browserOf(token.name)
    return when {
        name != null && system != null -> stringResource(Res.string.devices_browser_on, name, system)
        else -> name ?: system ?: token.name
    }
}

@Composable
private fun since(token: TokenDto): String = stringResource(Res.string.devices_since, dateText(token.createdDate().toString()))

@Composable
private fun lastUsed(token: TokenDto): String {
    val date = token.lastUsed().toLocalDateTime(TimeZone.currentSystemDefault()).date
    val today = today()
    return when (date) {
        today -> stringResource(Res.string.devices_used_today)
        today.minus(DatePeriod(days = 1)) -> stringResource(Res.string.devices_used_yesterday)
        else -> stringResource(Res.string.devices_used_on, dateText(date.toString()))
    }
}

private fun TokenDto.createdDate() = Instant.parse(createdAt).toLocalDateTime(TimeZone.currentSystemDefault()).date

/** As pessoas da casa, pelo nome: tocar noutra pessoa desativa ou reativa a conta dela. */
@Composable
private fun People(state: SettingsUi, me: String, onToggle: (UserDto) -> Unit, onAdd: () -> Unit, onRetry: () -> Unit) {
    val people = state.people
    when {
        !state.online -> Note(stringResource(Res.string.people_needs_network))
        state.peopleFailed -> Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.people_failed), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onRetry) { Text(stringResource(Res.string.retry)) }
        }
        people == null -> Unit
        else -> {
            people.forEach { user ->
                val isMe = user.id == me
                ListRow(
                    supportingContent = { Text(user.username) },
                    trailingContent = when {
                        isMe -> ({ Tag(stringResource(Res.string.people_you), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) })
                        user.disabled -> ({ Tag(stringResource(Res.string.people_disabled_tag), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant) })
                        else -> null
                    },
                    modifier = Modifier.clickable(enabled = !isMe && !state.busy) { onToggle(user) },
                ) { Text(user.displayName) }
            }
            OutlinedButton(onAdd, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), enabled = !state.busy) {
                Icon(painterResource(Res.drawable.ic_add), null)
                Text(stringResource(Res.string.people_add), Modifier.padding(start = 8.dp))
            }
        }
    }
}

/** A conta de outra pessoa: o nome, o nome de utilizador e a password inicial, que se lhe dá. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewPersonSheet(state: SettingsUi, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        SheetColumn {
            Text(stringResource(Res.string.people_new_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(Res.string.people_new_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.people_display_name)) }, singleLine = true)
            OutlinedTextField(
                username,
                { username = it.lowercase().filterNot(Char::isWhitespace) },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.setup_username)) },
                supportingText = { Text(stringResource(Res.string.setup_username_help)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
            )
            // A password inicial vê-se, porque é para a dar à pessoa, e não é a de quem a escreve.
            OutlinedTextField(
                password,
                { password = it },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.people_password)) },
                supportingText = { Text(stringResource(Res.string.setup_password_help)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
            )
            state.sheetError?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            SheetButtons(onDismiss, { onSave(username, name, password) }, enabled = name.isNotBlank() && username.isNotBlank() && password.length >= 8, busy = state.busy)
        }
    }
}

/** Mudar a própria password: a atual e a nova. As outras sessões terminam. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PasswordSheet(state: SettingsUi, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    val current = remember { TextFieldState() }
    val new = remember { TextFieldState() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        SheetColumn {
            Text(stringResource(Res.string.password_change), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(Res.string.password_change_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
            // O teclado por omissão destes campos é o de password, sem correção automática.
            OutlinedSecureTextField(
                current,
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.password_current)) },
                textObfuscationMode = TextObfuscationMode.Hidden,
            )
            OutlinedSecureTextField(
                new,
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.password_new)) },
                supportingText = { Text(stringResource(Res.string.setup_password_help)) },
                textObfuscationMode = TextObfuscationMode.Hidden,
            )
            state.sheetError?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            SheetButtons(
                onDismiss,
                { onSave(current.text.toString(), new.text.toString()) },
                enabled = current.text.isNotEmpty() && new.text.length >= 8,
                busy = state.busy,
            )
        }
    }
}

@Composable
private fun SheetButtons(onDismiss: () -> Unit, onSave: () -> Unit, enabled: Boolean, busy: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
        BusyButton(onSave, busy, stringResource(Res.string.save), enabled = enabled)
    }
}

@Composable
private fun Note(text: String) {
    Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
