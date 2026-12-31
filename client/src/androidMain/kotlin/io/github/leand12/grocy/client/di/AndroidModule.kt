package io.github.leand12.grocy.client.di

import android.content.Context
import android.os.Build
import io.github.leand12.grocy.client.data.AndroidConnectivity
import io.github.leand12.grocy.client.data.ClientKind
import io.github.leand12.grocy.client.data.Connectivity
import io.github.leand12.grocy.client.data.DataStoreDevicePreferences
import io.github.leand12.grocy.client.data.DataStoreSessionStorage
import io.github.leand12.grocy.client.data.DevicePreferences
import io.github.leand12.grocy.client.data.RoomRowStore
import io.github.leand12.grocy.client.data.RowStore
import io.github.leand12.grocy.client.data.SessionStorage
import io.github.leand12.grocy.client.data.SyncScheduler
import io.github.leand12.grocy.client.data.houseDatabase
import io.github.leand12.grocy.client.sync.WorkManagerScheduler
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.dsl.module

/** No telemóvel: a sessão cifrada e as preferências no DataStore, e a casa no Room. HTTP só numa versão de desenvolvimento. */
fun androidModule(context: Context, debuggable: Boolean) = module {
    single { HttpClient(OkHttp) }
    single<ClientKind> { ClientKind.Device(name = Build.MODEL, allowHttp = debuggable) }
    single<SessionStorage> { DataStoreSessionStorage(context) }
    single<DevicePreferences> { DataStoreDevicePreferences(context) }
    single<RowStore> { RoomRowStore(houseDatabase(context)) }
    single<Connectivity> { AndroidConnectivity(context) }
    single<SyncScheduler> { WorkManagerScheduler(context) }
}
