package io.github.leand12.grocy.client.di

import io.github.leand12.grocy.client.data.ClientKind
import io.github.leand12.grocy.client.data.MemoryRowStore
import io.github.leand12.grocy.client.data.MemorySessionStorage
import io.github.leand12.grocy.client.data.RowStore
import io.github.leand12.grocy.client.data.SessionStorage
import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import kotlinx.browser.window
import org.koin.dsl.module

/** Na web: a app vem do servidor, a sessão é o cookie, e a casa fica em memória. */
fun webModule() = module {
    single { HttpClient(Js) }
    single<ClientKind> { ClientKind.Web(window.location.origin) }
    single<SessionStorage> { MemorySessionStorage() }
    single<RowStore> { MemoryRowStore() }
}
