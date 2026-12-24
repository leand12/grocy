package io.github.leand12.grocy.client.ui

import androidx.compose.runtime.Composable

/**
 * Se o foco do teclado se deve ver, como o `:focus-visible` dos browsers: depois de usar o teclado, sim; depois de um
 * clique, não. O tema só desenha o anel do foco quando é true (ver o GrocyTheme).
 */
@Composable
expect fun focusVisible(): Boolean
