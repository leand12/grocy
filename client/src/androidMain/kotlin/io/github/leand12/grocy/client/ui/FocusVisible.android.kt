package io.github.leand12.grocy.client.ui

import androidx.compose.runtime.Composable

/** No telemóvel, tocar não foca os botões: o foco só aparece com um teclado ou um comando, e aí tem de se ver. */
@Composable
actual fun focusVisible(): Boolean = true
