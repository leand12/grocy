package io.github.leand12.grocy.client.di

import io.github.leand12.grocy.client.data.AlwaysOnline
import io.github.leand12.grocy.client.data.BrowserDevicePreferences
import io.github.leand12.grocy.client.data.ClientKind
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.DevicePreferences
import io.github.leand12.grocy.client.data.MemoryRowStore
import io.github.leand12.grocy.client.data.MemorySessionStorage
import io.github.leand12.grocy.client.data.RowStore
import io.github.leand12.grocy.client.data.SessionStorage
import io.github.leand12.grocy.client.data.SyncScheduler
import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import kotlinx.browser.window
import org.koin.dsl.module

/** Na web: a app vem do servidor, a sessão é o cookie, a casa fica em memória e as preferências no browser. */
fun webModule() = module {
    single { HttpClient(Js) }
    single<ClientKind> { ClientKind.Web(window.location.origin) }
    single<SessionStorage> { MemorySessionStorage() }
    single<DevicePreferences> { BrowserDevicePreferences() }
    single<RowStore> { MemoryRowStore() }
    single<Connectivity> { AlwaysOnline() }
    // A web escreve direto pela API, por isso nunca fica nada por enviar.
    single<SyncScheduler> { SyncScheduler {} }
}
