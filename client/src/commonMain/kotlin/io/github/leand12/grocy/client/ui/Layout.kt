package io.github.leand12.grocy.client.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** O mesmo movimento curto ao riscar um item da lista ou ao resolver um alerta. */
fun LazyItemScope.rowAnimation(): Modifier = Modifier.animateItem(
    fadeInSpec = tween(150),
    placementSpec = tween(180),
    fadeOutSpec = tween(150),
)

/** Os destinos da barra lateral dispensam o menu dos separadores. */
val LocalHasSidebar = staticCompositionLocalOf { false }

/** A largura máxima de uma lista ou de um formulário num ecrã largo: linhas mais compridas leem-se mal. */
val READABLE_WIDTH = 720.dp

/** O que fica livre no fim de uma lista com o botão de ler, para ele nunca tapar o último item. */
val FAB_CLEARANCE = 88.dp

/**
 * Uma lista que, num ecrã largo, fica ao centro com [READABLE_WIDTH] no máximo (docs/fluxos.md,
 * Navegação). As margens são da lista e não de fora dela, por isso a roda do rato funciona em toda a largura.
 */
@Composable
fun ReadableList(
    modifier: Modifier = Modifier,
    bottom: Dp = 0.dp,
    state: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    BoxWithConstraints(modifier) {
        val side = ((maxWidth - READABLE_WIDTH) / 2).coerceAtLeast(0.dp)
        LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(start = side, end = side, bottom = bottom), content = content)
    }
}
