package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.settings.SettingsDto

/**
 * As definições da casa (docs/clientes.md, Definições da casa). Leem-se da [House], que as recebe em
 * cada pull; gravam-se pela API, por isso precisam de rede.
 */
class HouseSettings(private val account: Account, private val sync: Sync) {

    suspend fun save(settings: SettingsDto) {
        account.api().putSettings(settings)
        sync.pull()
    }
}
