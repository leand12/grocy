package io.github.leand12.grocy.client.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.first

/** As preferências do aparelho no DataStore, à parte da sessão: não são segredo, por isso não se cifram. */
class DataStoreDevicePreferences(context: Context) : DevicePreferences {
    private val dataStore = PreferenceDataStoreFactory.create { context.applicationContext.preferencesDataStoreFile("preferences") }

    override suspend fun get(key: String): String? = dataStore.data.first()[stringPreferencesKey(key)]

    override suspend fun set(key: String, value: String) {
        dataStore.edit { it[stringPreferencesKey(key)] = value }
    }
}
