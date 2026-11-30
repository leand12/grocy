package io.github.leand12.grocy.client.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64

/**
 * A sessão no telemóvel: guardada no DataStore e cifrada com o Tink, com a chave no Android Keystore
 * (docs/clientes.md, Segurança no Android). A chave nunca sai do telemóvel, por isso uma cópia dos
 * ficheiros noutro aparelho não serve para nada.
 */
class DataStoreSessionStorage(context: Context) : SessionStorage {
    private val context = context.applicationContext
    private val dataStore = PreferenceDataStoreFactory.create { this.context.preferencesDataStoreFile("session") }

    private val aead: Aead by lazy {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(this.context, "session_keyset", "session_keyset")
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri("android-keystore://session_master_key")
            .build()
            .keysetHandle
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    override suspend fun load(): StoredSession? = withContext(Dispatchers.IO) {
        val sealed = dataStore.data.first()[SESSION] ?: return@withContext null
        // Se não se consegue decifrar (o Keystore foi limpo), é como não haver sessão: entra-se outra vez.
        runCatching {
            val json = aead.decrypt(Base64.decode(sealed), ASSOCIATED_DATA).decodeToString()
            ApiJson.decodeFromString(StoredSession.serializer(), json)
        }.getOrNull()
    }

    override suspend fun save(session: StoredSession) = withContext(Dispatchers.IO) {
        val json = ApiJson.encodeToString(StoredSession.serializer(), session)
        val sealed = Base64.encode(aead.encrypt(json.encodeToByteArray(), ASSOCIATED_DATA))
        dataStore.edit { it[SESSION] = sealed }
        Unit
    }

    private companion object {
        val SESSION = stringPreferencesKey("session")
        val ASSOCIATED_DATA = "grocy-session".encodeToByteArray()
    }
}
