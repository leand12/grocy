package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.catalog
import io.github.leand12.grocy.client.resources.history
import io.github.leand12.grocy.client.resources.ic_check_circle
import io.github.leand12.grocy.client.resources.ic_history
import io.github.leand12.grocy.client.resources.ic_inventory_2
import io.github.leand12.grocy.client.resources.ic_more_vert
import io.github.leand12.grocy.client.resources.ic_settings
import io.github.leand12.grocy.client.resources.more_options
import io.github.leand12.grocy.client.resources.settings
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * A largura mínima de um menu. O do Material encolhe até à opção mais comprida, e num telemóvel um menu de
 * palavras curtas ("Histórico") ficava uma tira estreita, difícil de acertar com o dedo.
 */
private val MENU_MIN_WIDTH = 200.dp

/** O mesmo menu em toda a app: mais largo do que o do Material e com os cantos das folhas e dos cartões. */
@Composable
fun AppMenu(expanded: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded,
        onDismissRequest = onDismiss,
        modifier = modifier.widthIn(min = MENU_MIN_WIDTH),
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        content = content,
    )
}

/**
 * Uma opção de um [AppMenu]: o ícone (ou a imagem) à esquerda, o texto e, à direita, um valor ("4 un"). A escolhida
 * ([selected]) tem o fundo e a marca, como na árvore das categorias. [depth] indenta as opções de uma árvore.
 */
@Composable
fun MenuOption(
    text: String,
    onClick: () -> Unit,
    icon: DrawableResource? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: String? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    color: Color = Color.Unspecified,
    italic: Boolean = false,
    depth: Int = 0,
) {
    // Uma opção que não se pode usar perde a cor, como as outras.
    val shown = if (enabled) color else Color.Unspecified
    DropdownMenuItem(
        text = { Text(text, color = shown, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal) },
        onClick = onClick,
        leadingIcon = leading ?: icon?.let { { Icon(painterResource(it), null, tint = shown.takeOrElse { LocalContentColor.current }) } },
        trailingIcon = when {
            trailing != null -> ({ Text(trailing, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) })
            selected -> ({ Icon(painterResource(Res.drawable.ic_check_circle), null, tint = MaterialTheme.colorScheme.primary) })
            else -> null
        },
        enabled = enabled,
        contentPadding = PaddingValues(start = MENU_PADDING + MENU_INDENT * depth, end = MENU_PADDING),
        modifier = Modifier.background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
    )
}

private val MENU_PADDING = 16.dp
private val MENU_INDENT: Dp = 20.dp

/** O que o menu ⋮ abre: o histórico, o catálogo e as definições (docs/fluxos.md, Navegação). */
class MenuActions(val onHistory: () -> Unit, val onCatalog: () -> Unit, val onSettings: () -> Unit)

/** O menu ⋮ da barra de topo dos separadores, com os ícones da barra lateral. */
@Composable
fun MoreMenu(menu: MenuActions) {
    if (LocalHasSidebar.current) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(Res.drawable.ic_more_vert, Res.string.more_options, { open = true })
        AppMenu(open, onDismiss = { open = false }) {
            MenuOption(stringResource(Res.string.history), { open = false; menu.onHistory() }, Res.drawable.ic_history)
            MenuOption(stringResource(Res.string.catalog), { open = false; menu.onCatalog() }, Res.drawable.ic_inventory_2)
            MenuOption(stringResource(Res.string.settings), { open = false; menu.onSettings() }, Res.drawable.ic_settings)
        }
    }
}
