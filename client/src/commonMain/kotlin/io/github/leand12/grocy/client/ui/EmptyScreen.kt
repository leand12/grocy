package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.Tab
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.empty_title
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Um separador ainda sem conteúdo: a barra de topo e o que lá vai aparecer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmptyScreen(tab: Tab, text: StringResource, icon: DrawableResource) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(tab.label)) }) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        // O ícone e o título ficam sempre à mesma altura, acima do meio; o texto, que tem mais ou menos
        // linhas conforme o separador, fica por baixo, para o título não saltar ao mudar de separador.
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Icon(
                painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.height(16.dp))
            Text(stringResource(Res.string.empty_title), style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(text),
                    modifier = Modifier.widthIn(max = 320.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
