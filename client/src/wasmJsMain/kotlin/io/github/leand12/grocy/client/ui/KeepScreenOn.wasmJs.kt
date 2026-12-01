package io.github.leand12.grocy.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

// A Screen Wake Lock API do browser. Os browsers que não a têm deixam o ecrã apagar-se, como antes.
private fun acquireWakeLock(): Unit =
    js("{ if (navigator.wakeLock) navigator.wakeLock.request('screen').then(function (lock) { globalThis.grocyWakeLock = lock; }).catch(function () {}); }")

private fun releaseWakeLock(): Unit =
    js("{ if (globalThis.grocyWakeLock) { globalThis.grocyWakeLock.release(); globalThis.grocyWakeLock = null; } }")

@Composable
actual fun KeepScreenOn() {
    DisposableEffect(Unit) {
        acquireWakeLock()
        onDispose { releaseWakeLock() }
    }
}
