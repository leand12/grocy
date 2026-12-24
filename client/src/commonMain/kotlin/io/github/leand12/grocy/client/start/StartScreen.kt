package io.github.leand12.grocy.client.start

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.data.Preparation
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.change_server
import io.github.leand12.grocy.client.resources.continue_action
import io.github.leand12.grocy.client.resources.download_text_device
import io.github.leand12.grocy.client.resources.download_text_web
import io.github.leand12.grocy.client.resources.download_title
import io.github.leand12.grocy.client.resources.error_generic
import io.github.leand12.grocy.client.resources.error_invalid_credentials
import io.github.leand12.grocy.client.resources.error_invalid_display_name
import io.github.leand12.grocy.client.resources.error_invalid_setup_code
import io.github.leand12.grocy.client.resources.error_invalid_username
import io.github.leand12.grocy.client.resources.error_missing
import io.github.leand12.grocy.client.resources.error_network
import io.github.leand12.grocy.client.resources.error_not_https
import io.github.leand12.grocy.client.resources.error_not_url
import io.github.leand12.grocy.client.resources.error_setup_done
import io.github.leand12.grocy.client.resources.error_short_password
import io.github.leand12.grocy.client.resources.error_too_many
import io.github.leand12.grocy.client.resources.error_username_taken
import io.github.leand12.grocy.client.resources.error_weak_password
import io.github.leand12.grocy.client.resources.ic_cloud_download
import io.github.leand12.grocy.client.resources.ic_error
import io.github.leand12.grocy.client.resources.ic_home
import io.github.leand12.grocy.client.resources.ic_key
import io.github.leand12.grocy.client.resources.ic_login
import io.github.leand12.grocy.client.resources.location_freezer
import io.github.leand12.grocy.client.resources.location_fridge
import io.github.leand12.grocy.client.resources.location_pantry
import io.github.leand12.grocy.client.resources.login_action
import io.github.leand12.grocy.client.resources.login_at
import io.github.leand12.grocy.client.resources.login_device
import io.github.leand12.grocy.client.resources.login_device_help
import io.github.leand12.grocy.client.resources.login_expired
import io.github.leand12.grocy.client.resources.login_title
import io.github.leand12.grocy.client.resources.login_username
import io.github.leand12.grocy.client.resources.meal_breakfast
import io.github.leand12.grocy.client.resources.meal_dinner
import io.github.leand12.grocy.client.resources.meal_lunch
import io.github.leand12.grocy.client.resources.meal_snack
import io.github.leand12.grocy.client.resources.password
import io.github.leand12.grocy.client.resources.prepare_action
import io.github.leand12.grocy.client.resources.prepare_categories
import io.github.leand12.grocy.client.resources.profile_prepare
import io.github.leand12.grocy.client.resources.prepare_list
import io.github.leand12.grocy.client.resources.prepare_list_default
import io.github.leand12.grocy.client.resources.prepare_list_help
import io.github.leand12.grocy.client.resources.prepare_products
import io.github.leand12.grocy.client.resources.prepare_locations
import io.github.leand12.grocy.client.resources.prepare_meals
import io.github.leand12.grocy.client.resources.prepare_skip
import io.github.leand12.grocy.client.resources.prepare_stores
import io.github.leand12.grocy.client.resources.prepare_stores_and_list
import io.github.leand12.grocy.client.resources.prepare_stores_help
import io.github.leand12.grocy.client.resources.prepare_text
import io.github.leand12.grocy.client.resources.prepare_title
import io.github.leand12.grocy.client.resources.retry
import io.github.leand12.grocy.client.resources.server_field
import io.github.leand12.grocy.client.resources.server_help
import io.github.leand12.grocy.client.resources.server_text
import io.github.leand12.grocy.client.resources.server_title
import io.github.leand12.grocy.client.resources.setup_action
import io.github.leand12.grocy.client.resources.setup_code
import io.github.leand12.grocy.client.resources.setup_display_name
import io.github.leand12.grocy.client.resources.setup_log
import io.github.leand12.grocy.client.resources.setup_password_help
import io.github.leand12.grocy.client.resources.setup_text
import io.github.leand12.grocy.client.resources.setup_title
import io.github.leand12.grocy.client.resources.setup_username
import io.github.leand12.grocy.client.resources.setup_username_help
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Os passos antes da app: o servidor, a casa nova ou a entrada, a descarga e "Preparar a casa". */
@Composable
fun StartScreen(state: StartState, vm: StartViewModel) {
    when (state.step) {
        Step.Loading, Step.Done -> Loading()
        Step.Server -> ServerStep(state, vm)
        Step.Setup -> SetupStep(state, vm)
        Step.Login -> LoginStep(state, vm)
        Step.Downloading -> DownloadStep(state, vm)
        Step.Prepare -> PrepareStep(state, vm)
    }
}

@Composable
private fun Loading() = Surface(Modifier.fillMaxSize()) {
    Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun ServerStep(state: StartState, vm: StartViewModel) {
    var server by rememberSaveable { mutableStateOf(state.server.ifEmpty { "https://" }) }
    Page(Res.drawable.ic_home, Res.string.server_title, state.error) {
        Paragraph(Res.string.server_text)
        Field(server, { server = it }, Res.string.server_field, Res.string.server_help, KeyboardType.Uri, ImeAction.Go) { vm.submitServer(server) }
        Button({ vm.submitServer(server) }, Modifier.fillMaxWidth(), enabled = !state.busy) { Text(stringResource(Res.string.continue_action)) }
    }
}

@Composable
private fun SetupStep(state: StartState, vm: StartViewModel) {
    var code by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    val password = rememberTextFieldState()
    val submit = { vm.submitSetup(code, username, name, password.text.toString()) }
    Page(Res.drawable.ic_key, Res.string.setup_title, state.error) {
        Paragraph(Res.string.setup_text)
        Text(
            stringResource(Res.string.setup_log),
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(12.dp),
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
        )
        Field(code, { code = it }, Res.string.setup_code, keyboardType = KeyboardType.Ascii)
        Field(username, { username = it }, Res.string.setup_username, Res.string.setup_username_help, KeyboardType.Ascii)
        Field(name, { name = it }, Res.string.setup_display_name)
        PasswordField(password, Res.string.password, Res.string.setup_password_help, ImeAction.Done, onImeAction = submit)
        Button(submit, Modifier.fillMaxWidth(), enabled = !state.busy) { Text(stringResource(Res.string.setup_action)) }
        if (state.askServer) ChangeServer(vm)
    }
}

@Composable
private fun LoginStep(state: StartState, vm: StartViewModel) {
    var username by rememberSaveable { mutableStateOf(state.username) }
    val password = rememberTextFieldState()
    var device by rememberSaveable { mutableStateOf(state.deviceName) }
    val submit = { vm.submitLogin(username, password.text.toString(), device) }
    Page(Res.drawable.ic_login, Res.string.login_title, state.error) {
        if (state.askServer) Paragraph(stringResource(Res.string.login_at, state.server.substringAfter("://")))
        if (state.expired) Notice(stringResource(Res.string.login_expired))
        Field(username, { username = it }, Res.string.login_username, keyboardType = KeyboardType.Ascii)
        val passwordAction = if (state.askServer) ImeAction.Next else ImeAction.Done
        PasswordField(password, Res.string.password, imeAction = passwordAction, onImeAction = submit)
        if (state.askServer) {
            Field(device, { device = it }, Res.string.login_device, Res.string.login_device_help, imeAction = ImeAction.Done, onImeAction = submit)
        }
        Button(submit, Modifier.fillMaxWidth(), enabled = !state.busy) { Text(stringResource(Res.string.login_action)) }
        if (state.askServer) ChangeServer(vm)
    }
}

@Composable
private fun DownloadStep(state: StartState, vm: StartViewModel) {
    Page(Res.drawable.ic_cloud_download, Res.string.download_title, state.error) {
        if (state.error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        Paragraph(if (state.askServer) Res.string.download_text_device else Res.string.download_text_web)
        if (state.error != null) {
            Button(vm::retryDownload, Modifier.fillMaxWidth(), enabled = !state.busy) { Text(stringResource(Res.string.retry)) }
        }
    }
}

@Composable
private fun PrepareStep(state: StartState, vm: StartViewModel) {
    val meals = listOf(Res.string.meal_breakfast, Res.string.meal_lunch, Res.string.meal_snack, Res.string.meal_dinner).map { it to stringResource(it) }
    // Cada localização leva o seu tipo de armazenamento (docs/modelo-de-dados.md, Armazenamento).
    val storages = listOf(Res.string.location_fridge to Storage.FRIDGE, Res.string.location_freezer to Storage.FREEZER, Res.string.location_pantry to Storage.AMBIENT)
        .map { (name, storage) -> stringResource(name) to storage }
    // Guardam-se os desmarcados, pela chave e não pelo nome: na web, os nomes chegam depois do primeiro desenho, e uma
    // lista dos marcados feita com eles ficava com nomes vazios, e tudo aparecia desmarcado.
    val skippedMeals = remember { mutableStateListOf<StringResource>() }
    val skippedStorages = remember { mutableStateListOf<String>() }
    val categories = suggestedCategories()
    var chosenCategories by rememberSaveable { mutableStateOf(state.suggestCategories) }
    // Sem as categorias, os produtos ficam desmarcados; ao voltar a marcá-las, voltam como estavam.
    var chosenProducts by rememberSaveable { mutableStateOf(state.suggestCategories) }
    var stores by rememberSaveable { mutableStateOf("") }
    // Null enquanto não se escreve: o nome sugerido também chega depois, na web.
    val defaultList = stringResource(Res.string.prepare_list_default)
    var typedList by rememberSaveable { mutableStateOf<String?>(null) }
    val list = typedList ?: defaultList
    val submit = {
        vm.prepare(
            Preparation(
                mealSlots = meals.filter { it.first !in skippedMeals }.map { it.second },
                locations = storages.filter { it.second !in skippedStorages },
                stores = stores.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
                firstList = list.trim().ifEmpty { null },
                categories = if (chosenCategories) categories else emptyList(),
                basicProducts = chosenCategories && chosenProducts,
            ),
        )
    }
    Page(null, Res.string.prepare_title, state.error) {
        Paragraph(Res.string.prepare_text)
        Group(Res.string.prepare_meals)
        Column { meals.forEach { (key, name) -> Check(name, key !in skippedMeals) { on -> if (on) skippedMeals -= key else skippedMeals += key } } }
        Group(Res.string.prepare_locations)
        Column { storages.forEach { (name, storage) -> Check(name, storage !in skippedStorages) { on -> if (on) skippedStorages -= storage else skippedStorages += storage } } }
        if (state.suggestCategories) {
            Group(Res.string.prepare_categories)
            Check(stringResource(Res.string.profile_prepare), chosenCategories) { chosenCategories = it }
            Check(stringResource(Res.string.prepare_products), chosenCategories && chosenProducts, enabled = chosenCategories) { chosenProducts = it }
        }
        Group(Res.string.prepare_stores_and_list)
        Field(stores, { stores = it }, Res.string.prepare_stores, Res.string.prepare_stores_help)
        Field(list, { typedList = it }, Res.string.prepare_list, Res.string.prepare_list_help, imeAction = ImeAction.Done, onImeAction = submit)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(vm::skipPrepare, enabled = !state.busy) { Text(stringResource(Res.string.prepare_skip)) }
            Button(submit, enabled = !state.busy) { Text(stringResource(Res.string.prepare_action)) }
        }
    }
}

/** Uma página da entrada: estreita e centrada na web, com o ícone, o título e o erro, se houver. */
@Composable
private fun Page(icon: DrawableResource?, title: StringResource, error: StartError?, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (icon != null) {
                    Box(
                        Modifier.size(56.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Text(stringResource(title), style = MaterialTheme.typography.headlineMedium)
                if (error != null) ErrorNotice(error)
                content()
            }
        }
    }
}

@Composable
private fun Paragraph(text: StringResource) = Paragraph(stringResource(text))

@Composable
private fun Paragraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Notice(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp)).padding(12.dp),
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun ErrorNotice(error: StartError) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(12.dp)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(painterResource(Res.drawable.ic_error), contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(20.dp))
        Text(error.text(), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StartError.text(): String = when (this) {
    StartError.Network -> stringResource(Res.string.error_network)
    StartError.NotUrl -> stringResource(Res.string.error_not_url)
    StartError.NotHttps -> stringResource(Res.string.error_not_https)
    StartError.TooManyAttempts -> stringResource(Res.string.error_too_many)
    StartError.MissingFields -> stringResource(Res.string.error_missing)
    StartError.ShortPassword -> stringResource(Res.string.error_short_password)
    is StartError.Api -> when (code) {
        "invalid_credentials" -> stringResource(Res.string.error_invalid_credentials)
        "invalid_setup_code" -> stringResource(Res.string.error_invalid_setup_code)
        "setup_done" -> stringResource(Res.string.error_setup_done)
        "weak_password" -> stringResource(Res.string.error_weak_password)
        "invalid_username" -> stringResource(Res.string.error_invalid_username)
        "invalid_display_name" -> stringResource(Res.string.error_invalid_display_name)
        "username_taken" -> stringResource(Res.string.error_username_taken)
        else -> stringResource(Res.string.error_generic, code)
    }
}

@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: StringResource,
    help: StringResource? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {},
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        supportingText = help?.let { { Text(stringResource(it)) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { onImeAction() }, onGo = { onImeAction() }),
    )
}

/** Um [Field] para a password, que nunca se mostra. */
@Composable
private fun PasswordField(
    state: TextFieldState,
    label: StringResource,
    help: StringResource? = null,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {},
) {
    OutlinedSecureTextField(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        supportingText = help?.let { { Text(stringResource(it)) } },
        textObfuscationMode = TextObfuscationMode.Hidden,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction, autoCorrectEnabled = false),
        // Como no Field: Done e Go chamam onImeAction, e as outras ações (Next) fazem o habitual.
        onKeyboardAction = { default -> if (imeAction == ImeAction.Done || imeAction == ImeAction.Go) onImeAction() else default() },
    )
}

@Composable
private fun ChangeServer(vm: StartViewModel) {
    TextButton(vm::changeServer, Modifier.fillMaxWidth()) { Text(stringResource(Res.string.change_server)) }
}

@Composable
private fun Group(title: StringResource) {
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Check(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).clickable(enabled = enabled) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(checked, onCheckedChange = onChange, enabled = enabled)
        // A transparência que o Material dá ao texto de um controlo desativado.
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        )
    }
}
