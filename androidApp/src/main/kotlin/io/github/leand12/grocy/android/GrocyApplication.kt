package io.github.leand12.grocy.android

import android.app.Application
import android.content.pm.ApplicationInfo
import io.github.leand12.grocy.client.di.androidModule
import io.github.leand12.grocy.client.di.appModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class GrocyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // A versão de desenvolvimento aceita HTTP, para o servidor local por `adb reverse`.
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        startKoin {
            androidContext(this@GrocyApplication)
            modules(appModules(androidModule(this@GrocyApplication, debuggable)))
        }
    }
}
