package io.github.leand12.grocy.client.data

/**
 * As preferências deste aparelho (docs/clientes.md, Preferências do aparelho): o que depende do ecrã, como a vista
 * das receitas. Ficam no aparelho e não vão para o servidor; o que não se conseguir ler vale como não escolhido.
 */
interface DevicePreferences {
    suspend fun get(key: String): String?

    suspend fun set(key: String, value: String)
}

/** Nos testes: valem enquanto a app está aberta. */
class MemoryDevicePreferences : DevicePreferences {
    private val values = mutableMapOf<String, String>()

    override suspend fun get(key: String) = values[key]

    override suspend fun set(key: String, value: String) {
        values[key] = value
    }
}
