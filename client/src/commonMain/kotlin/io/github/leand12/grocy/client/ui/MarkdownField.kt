package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.data.MarkdownBlock
import io.github.leand12.grocy.client.data.MarkdownInline
import io.github.leand12.grocy.client.data.TextEdit
import io.github.leand12.grocy.client.data.newLine
import io.github.leand12.grocy.client.data.toggle
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_format_bold
import io.github.leand12.grocy.client.resources.ic_format_italic
import io.github.leand12.grocy.client.resources.ic_format_list_bulleted
import io.github.leand12.grocy.client.resources.ic_format_list_numbered
import io.github.leand12.grocy.client.resources.ic_title
import io.github.leand12.grocy.client.resources.ic_visibility
import io.github.leand12.grocy.client.resources.markdown_bold
import io.github.leand12.grocy.client.resources.markdown_bullets
import io.github.leand12.grocy.client.resources.markdown_heading
import io.github.leand12.grocy.client.resources.markdown_italic
import io.github.leand12.grocy.client.resources.markdown_numbered
import io.github.leand12.grocy.client.resources.markdown_preview
import io.github.leand12.grocy.client.resources.markdown_preview_empty
import io.github.leand12.grocy.client.resources.markdown_write
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** A forma do campo de texto contornado, para a vista do que se escreveu ter os mesmos cantos. */
private val PREVIEW_SHAPE = RoundedCornerShape(4.dp)

/**
 * Um campo de texto em markdown (a preparação de uma receita, a descrição de um produto), com uma barra por cima para o
 * título, o negrito, o itálico e as listas (docs/clientes.md, Formulários): quem escreve não precisa de saber o markdown.
 * A barra só tem o que o [MarkdownText] mostra. Com um teclado, Ctrl+B e Ctrl+I também servem. O Enter num item de lista
 * começa o seguinte, e o olho, à direita, mostra o texto como vai ficar; tocar nele volta a escrever.
 *
 * O texto continua a ser de quem chama ([value]); o campo só guarda o que está escolhido, que os botões precisam.
 */
@Composable
fun MarkdownField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    minLines: Int = 1,
    enabled: Boolean = true,
) {
    var selection by remember { mutableStateOf(TextRange(value.length)) }
    var composition by remember { mutableStateOf<TextRange?>(null) }
    // Se o texto mudar por fora (a receita acabou de chegar), a escolha não pode ficar para lá do fim.
    val field = TextFieldValue(
        value,
        TextRange(selection.start.coerceIn(0, value.length), selection.end.coerceIn(0, value.length)),
        composition?.takeIf { it.max <= value.length },
    )
    val focus = remember { FocusRequester() }
    var preview by remember { mutableStateOf(false) }

    fun change(result: TextEdit) {
        selection = TextRange(result.start, result.end)
        composition = null
        if (result.text != value) onValueChange(result.text)
    }

    fun apply(edit: TextEdit.() -> TextEdit) {
        change(TextEdit(value, field.selection.min, field.selection.max).edit())
        // Na web, o botão fica com o foco: devolve-se ao campo, para se continuar a escrever.
        focus.requestFocus()
    }

    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val formatting = enabled && !preview
            IconAction(Res.drawable.ic_title, Res.string.markdown_heading, { apply { toggle(MarkdownBlock.Heading) } }, enabled = formatting)
            IconAction(Res.drawable.ic_format_bold, Res.string.markdown_bold, { apply { toggle(MarkdownInline.Bold) } }, enabled = formatting)
            IconAction(Res.drawable.ic_format_italic, Res.string.markdown_italic, { apply { toggle(MarkdownInline.Italic) } }, enabled = formatting)
            IconAction(Res.drawable.ic_format_list_bulleted, Res.string.markdown_bullets, { apply { toggle(MarkdownBlock.Bullet) } }, enabled = formatting)
            IconAction(Res.drawable.ic_format_list_numbered, Res.string.markdown_numbered, { apply { toggle(MarkdownBlock.Numbered) } }, enabled = formatting)
            Spacer(Modifier.weight(1f))
            // Ligado, tem fundo, e um leitor de ecrã diz que está ligado.
            val previewLabel = stringResource(Res.string.markdown_preview)
            ActionTooltip(previewLabel) {
                IconToggleButton(
                    preview,
                    { preview = it },
                    enabled = enabled,
                    colors = IconButtonDefaults.iconToggleButtonColors(
                        checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) { Icon(painterResource(Res.drawable.ic_visibility), previewLabel) }
            }
        }
        if (preview) {
            Column(
                Modifier.fillMaxWidth()
                    // A altura do campo com as mesmas linhas, para o resto do formulário não saltar.
                    .heightIn(min = (minLines * 24 + 32).dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, PREVIEW_SHAPE)
                    .shapedClickable(PREVIEW_SHAPE, enabled, stringResource(Res.string.markdown_write)) { preview = false }
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                label?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (value.isBlank()) {
                    Text(stringResource(Res.string.markdown_preview_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    MarkdownText(value)
                }
            }
            return@Column
        }
        OutlinedTextField(
            field,
            onValueChange = {
                // Um Enter é o texto de antes com uma mudança de linha no cursor: numa lista, começa o item seguinte.
                val at = field.selection.start
                val enter = field.selection.collapsed && it.selection == TextRange(at + 1) && it.text.length == value.length + 1 &&
                    it.text[at] == '\n' && it.text.startsWith(value.substring(0, at)) && it.text.endsWith(value.substring(at))
                if (enter) {
                    change(TextEdit(value, at).newLine())
                } else {
                    selection = it.selection
                    composition = it.composition
                    if (it.text != value) onValueChange(it.text)
                }
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { event ->
                val style = when (event.key) {
                    Key.B -> MarkdownInline.Bold
                    Key.I -> MarkdownInline.Italic
                    else -> null
                }
                if (style == null || event.type != KeyEventType.KeyDown || !(event.isCtrlPressed || event.isMetaPressed)) return@onPreviewKeyEvent false
                apply { toggle(style) }
                true
            },
            enabled = enabled,
            label = label?.let { { Text(it) } },
            minLines = minLines,
        )
    }
}
