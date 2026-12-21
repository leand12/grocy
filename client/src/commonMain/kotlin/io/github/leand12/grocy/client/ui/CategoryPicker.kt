package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import io.github.leand12.grocy.client.data.CategoryLine
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.category_new_option
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_expand_less
import io.github.leand12.grocy.client.resources.ic_expand_more
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Uma categoria escolhida numa árvore (docs/clientes.md, Catálogo): um campo com o caminho dela
 * ("Legumes e vegetais › Tubérculos"), que abre um menu com as categorias indentadas. Uma fila de chips
 * com os caminhos crescia com cada categoria nova. Com [onCreate], o menu acaba em "Nova categoria…"
 * (docs/fluxos.md, Criar onde se escolhe).
 */
@Composable
fun CategoryField(
    label: String,
    categories: List<CategoryLine>,
    selected: String?,
    noneLabel: String,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onCreate: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    var width by remember { mutableStateOf(Dp.Unspecified) }
    val density = LocalDensity.current
    Box(modifier.onSizeChanged { width = with(density) { it.width.toDp() } }) {
        OutlinedTextField(
            value = categories.firstOrNull { it.id == selected }?.path ?: noneLabel,
            onValueChange = {},
            modifier = Modifier.fillMaxWidth(),
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { Icon(painterResource(if (open) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more), null) },
        )
        // O campo só se lê: o toque abre o menu.
        Box(Modifier.matchParentSize().clickable(enabled = enabled) { open = true })
        // O menu mede-se pelo conteúdo: só com "Nenhuma", ficava mais estreito do que o campo.
        CategoryMenu(open, onDismiss = { open = false }, categories, selected, noneLabel, onSelect, Modifier.widthIn(min = width), onCreate)
    }
}

/**
 * O menu com a árvore das categorias: [noneLabel] primeiro ("Nenhuma", "Todas as categorias"), depois cada
 * uma indentada e, com [onCreate], "Nova categoria…" no fim.
 */
@Composable
fun CategoryMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    categories: List<CategoryLine>,
    selected: String?,
    noneLabel: String,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    onCreate: (() -> Unit)? = null,
) {
    AppMenu(expanded, onDismiss, modifier) {
        @Composable
        fun option(id: String?, name: String, depth: Int) {
            MenuOption(
                name,
                onClick = {
                    onDismiss()
                    onSelect(id)
                },
                selected = id == selected,
                italic = id == null,
                depth = depth,
            )
        }
        option(null, noneLabel, 0)
        categories.forEach { option(it.id, it.name, it.depth) }
        if (onCreate != null) {
            HorizontalDivider()
            MenuOption(
                stringResource(Res.string.category_new_option),
                onClick = {
                    onDismiss()
                    onCreate()
                },
                icon = Res.drawable.ic_add,
            )
        }
    }
}
