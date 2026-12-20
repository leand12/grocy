package io.github.leand12.grocy.client.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.close
import io.github.leand12.grocy.client.resources.ic_close
import io.github.leand12.grocy.client.resources.scan_hint
import io.github.leand12.grocy.client.resources.scan_type
import io.github.leand12.grocy.client.resources.scan_use
import io.github.leand12.grocy.client.ui.ActionTooltip
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Se este cliente lê códigos com a câmara: o telemóvel sim; a web não (docs/fluxos.md, percurso 3). */
expect val canScanBarcodes: Boolean

/** A câmara a ler códigos de barras. Pede a permissão da câmara, se ainda não a tiver. */
@Composable
expect fun CameraScanner(onCode: (String) -> Unit, modifier: Modifier = Modifier)

/**
 * O ecrã de ler um código: a câmara a toda a largura e, em baixo, um campo para o escrever à mão
 * (um código estragado, ou um leitor USB). Fecha-se ao primeiro código lido.
 */
@Composable
fun ScanDialog(onCode: (String) -> Unit, onDismiss: () -> Unit) {
    var done by remember { mutableStateOf(false) }
    val once = { code: String ->
        if (!done) {
            done = true
            onCode(code.trim())
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // A imagem da câmara é escura em qualquer tema; o texto por cima vai a branco.
        Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            Box(Modifier.fillMaxSize()) {
                CameraScanner(once, Modifier.fillMaxSize())
                val close = stringResource(Res.string.close)
                ActionTooltip(close, Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp)) {
                    IconButton(onDismiss) { Icon(painterResource(Res.drawable.ic_close), close, tint = Color.White) }
                }
                var typed by remember { mutableStateOf("") }
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.6f))
                        .windowInsetsPadding(WindowInsets.safeDrawing).imePadding().padding(16.dp),
                ) {
                    Text(stringResource(Res.string.scan_hint), style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it.filterNot(Char::isWhitespace) },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        label = { Text(stringResource(Res.string.scan_type)) },
                        singleLine = true,
                        trailingIcon = { TextButton({ if (typed.isNotEmpty()) once(typed) }) { Text(stringResource(Res.string.scan_use)) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (typed.isNotEmpty()) once(typed) }),
                    )
                }
            }
        }
    }
}
