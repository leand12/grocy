package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** A mesma descrição para o leitor de ecrã, o rato e o toque prolongado. */
@Composable
fun IconAction(
    icon: DrawableResource,
    label: StringResource,
    onClick: () -> Unit,
    enabled: Boolean = true,
    outlined: Boolean = false,
) {
    val description = stringResource(label)
    ActionTooltip(description) {
        if (outlined) {
            OutlinedIconButton(onClick, enabled = enabled) { Icon(painterResource(icon), description) }
        } else {
            IconButton(onClick, enabled = enabled) { Icon(painterResource(icon), description) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionTooltip(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // O peso de uma célula do Plano tem de ficar no filho direto da linha.
    Box(modifier) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = { PlainTooltip { Text(label) } },
            state = rememberTooltipState(),
            content = content,
        )
    }
}
