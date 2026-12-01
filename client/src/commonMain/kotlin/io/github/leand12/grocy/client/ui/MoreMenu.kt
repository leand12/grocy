package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.catalog
import io.github.leand12.grocy.client.resources.history
import io.github.leand12.grocy.client.resources.ic_more_vert
import io.github.leand12.grocy.client.resources.more_options
import io.github.leand12.grocy.client.resources.settings
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** O que o menu ⋮ abre: o histórico, o catálogo e as definições (docs/fluxos.md, Navegação). */
class MenuActions(val onHistory: () -> Unit, val onCatalog: () -> Unit, val onSettings: () -> Unit)

/** O menu ⋮ da barra de topo dos separadores. */
@Composable
fun MoreMenu(menu: MenuActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(painterResource(Res.drawable.ic_more_vert), stringResource(Res.string.more_options)) }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(Res.string.history)) }, onClick = { open = false; menu.onHistory() })
            DropdownMenuItem(text = { Text(stringResource(Res.string.catalog)) }, onClick = { open = false; menu.onCatalog() })
            DropdownMenuItem(text = { Text(stringResource(Res.string.settings)) }, onClick = { open = false; menu.onSettings() })
        }
    }
}
