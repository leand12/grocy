package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.settings.SettingsDto
import io.github.leand12.grocy.sync.DeletedDto
import io.github.leand12.grocy.sync.SyncChangesDto
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HouseStoreTest {

    private fun named(id: String, name: String) = NamedItemDto(id, name, 0)

    private fun changes(
        head: Long,
        full: Boolean = false,
        stores: List<NamedItemDto> = emptyList(),
        deleted: List<DeletedDto> = emptyList(),
        settings: SettingsDto = SettingsDto(5),
    ) = SyncChangesDto(
        head, full, emptyList(), emptyList(), emptyList(), stores, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
        emptyList(), emptyList(), settings, deleted,
    )

    @Test
    fun `antes de ler o que está guardado não há casa`() = runTest {
        val store = HouseStore(MemoryRowStore())
        assertNull(store.house.value)
        assertEquals(0, store.load().cursor)
        assertTrue(store.load().isEmpty)
    }

    @Test
    fun `um pull junta as linhas novas e tira as apagadas`() = runTest {
        val store = HouseStore(MemoryRowStore())
        store.applyPull(changes(3, full = true, stores = listOf(named("a", "Mercado"), named("b", "Talho"))))
        val house = store.applyPull(
            changes(5, stores = listOf(named("a", "Mercado da vila")), deleted = listOf(DeletedDto("store", "b"))),
        )

        assertEquals(5, house.cursor)
        assertEquals(mapOf("a" to named("a", "Mercado da vila")), house.stores)
        assertEquals(house, store.house.value)
    }

    @Test
    fun `as definições vêm inteiras em cada pull`() = runTest {
        val store = HouseStore(MemoryRowStore())
        assertEquals(5, store.load().settings.dueSoonDays)
        store.applyPull(changes(3, full = true))

        assertEquals(SettingsDto(8), store.applyPull(changes(4, settings = SettingsDto(8))).settings)
    }

    @Test
    fun `um pull completo substitui tudo o que havia`() = runTest {
        val store = HouseStore(MemoryRowStore())
        store.applyPull(changes(3, full = true, stores = listOf(named("a", "Talho"), named("s", "Mercado"))))
        val house = store.applyPull(changes(9, full = true, stores = listOf(named("c", "Feira"))))

        assertEquals(setOf("c"), house.stores.keys)
    }

    @Test
    fun `a casa guardada volta igual noutro arranque`() = runTest {
        val rows = MemoryRowStore()
        val before = HouseStore(rows).applyPull(changes(7, full = true, stores = listOf(named("a", "Mercado")), settings = SettingsDto(9)))

        assertEquals(before, HouseStore(rows).load())
    }

    @Test
    fun `um apagamento de uma tabela que o cliente não guarda é ignorado`() = runTest {
        val store = HouseStore(MemoryRowStore())
        store.applyPull(changes(1, full = true, stores = listOf(named("a", "Mercado"))))
        val house = store.applyPull(changes(2, deleted = listOf(DeletedDto("recipe", "a"))))

        assertEquals(setOf("a"), house.stores.keys)
    }

    @Test
    fun `esquecer a casa volta ao cursor zero`() = runTest {
        val rows = MemoryRowStore()
        val store = HouseStore(rows)
        store.applyPull(changes(4, full = true, stores = listOf(named("a", "Mercado"))))
        store.clear()

        assertEquals(House(), store.house.value)
        assertEquals(House(), HouseStore(rows).load())
    }
}
