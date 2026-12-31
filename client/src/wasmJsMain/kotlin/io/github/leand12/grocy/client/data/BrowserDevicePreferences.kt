package io.github.leand12.grocy.client.data

import kotlinx.browser.window

/**
 * Na web, as preferências ficam no `localStorage` deste browser. Numa janela privada, ou com os dados do site
 * bloqueados, o `localStorage` pode falhar: aí vale como não escolhido, e a escolha dura até fechar a página.
 */
class BrowserDevicePreferences : DevicePreferences {
    private val fallback = MemoryDevicePreferences()

    override suspend fun get(key: String): String? = runCatching { window.localStorage.getItem(KEY_PREFIX + key) }.getOrNull() ?: fallback.get(key)

    override suspend fun set(key: String, value: String) {
        fallback.set(key, value)
        runCatching { window.localStorage.setItem(KEY_PREFIX + key, value) }
    }

    private companion object {
        const val KEY_PREFIX = "grocy."
    }
}
