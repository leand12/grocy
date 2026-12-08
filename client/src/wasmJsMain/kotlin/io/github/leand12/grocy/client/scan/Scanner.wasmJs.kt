package io.github.leand12.grocy.client.scan

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

// Na web não há câmara: escreve-se o código num campo, ou usa-se um leitor USB (docs/fluxos.md, percurso 3).
actual val canScanBarcodes: Boolean = false

@Composable
actual fun CameraScanner(onCode: (String) -> Unit, modifier: Modifier) = Unit
