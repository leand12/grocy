package io.github.leand12.grocy.client.ui

import androidx.compose.runtime.Composable

/** Enquanto estiver no ecrã, o ecrã não se apaga: é o que acontece com uma receita aberta (docs/fluxos.md, percurso 5). */
@Composable
expect fun KeepScreenOn()
