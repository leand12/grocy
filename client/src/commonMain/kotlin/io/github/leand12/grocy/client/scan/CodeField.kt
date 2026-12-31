package io.github.leand12.grocy.client.scan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.code_field
import io.github.leand12.grocy.client.resources.code_field_hint
import io.github.leand12.grocy.client.resources.ic_barcode_scanner
import io.github.leand12.grocy.client.resources.scan_action
import io.github.leand12.grocy.client.ui.BusyIcon
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * O campo onde se escreve um código (docs/fluxos.md, Navegação). Serve também um leitor USB, que
 * escreve como um teclado e acaba com Enter. Depois de procurar, o campo fica vazio para o seguinte.
 */
@Composable
fun CodeField(onCode: (String) -> Unit, modifier: Modifier = Modifier, focus: FocusRequester? = null, searching: Boolean = false) {
    var code by remember { mutableStateOf("") }
    val submit = {
        val clean = code.trim()
        if (clean.isNotEmpty()) onCode(clean)
        code = ""
    }
    OutlinedTextField(
        value = code,
        onValueChange = { code = it.filterNot(Char::isWhitespace) },
        modifier = modifier
            .let { if (focus != null) it.focusRequester(focus) else it }
            // Num teclado físico, ou num leitor USB, o Enter procura logo.
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Enter && event.type == KeyEventType.KeyDown) {
                    submit()
                    true
                } else {
                    false
                }
            },
        placeholder = { Text(stringResource(Res.string.code_field)) },
        // Enquanto o servidor procura o código lido, a roda fica no lugar do ícone.
        leadingIcon = { if (searching) BusyIcon() else Icon(painterResource(Res.drawable.ic_barcode_scanner), null) },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit() }),
    )
}

/** Na web, num ecrã estreito, o botão de ler abre só o campo: não há câmara. */
@Composable
fun CodeDialog(onCode: (String) -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.scan_action)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.code_field_hint))
                CodeField(onCode, Modifier.fillMaxWidth(), focus)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
