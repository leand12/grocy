package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.sync.SyncChangesDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Uma linha sincronizada, guardada com o JSON da API tal como veio do pull. */
data class StoredRow(val entity: String, val id: String, val json: String)

/** O que fica guardado: as linhas e o cursor do último pull. */
data class StoredHouse(val cursor: Long, val rows: List<StoredRow>)

/**
 * Onde a casa fica guardada entre arranques: no telemóvel, o Room; na web, só a memória.
 * Guarda o JSON da API em vez de uma tabela por entidade: as contas fazem-se em Kotlin sobre a [House],
 * e um campo novo no servidor não obriga a migrar a base do telemóvel.
 */
interface RowStore {
    suspend fun load(): StoredHouse

    /** Numa só transação. Com [replaceAll], o que estava guardado é apagado primeiro. */
    suspend fun write(replaceAll: Boolean, upserts: List<StoredRow>, deletes: List<Pair<String, String>>, cursor: Long)
}

class MemoryRowStore : RowStore {
    private var stored = StoredHouse(0, emptyList())

    override suspend fun load() = stored

    override suspend fun write(replaceAll: Boolean, upserts: List<StoredRow>, deletes: List<Pair<String, String>>, cursor: Long) {
        val rows = (if (replaceAll) emptyMap() else stored.rows.associateBy { it.entity to it.id }).toMutableMap()
        upserts.forEach { rows[it.entity to it.id] = it }
        deletes.forEach { rows.remove(it) }
        stored = StoredHouse(cursor, rows.values.toList())
    }
}

/**
 * A casa que os ecrãs leem, sempre inteira: cada pull aplica-se de uma vez, primeiro no [RowStore] e
 * depois em [house], por isso nunca se vê meio pull (docs/modelo-de-dados.md, Sincronização).
 */
class HouseStore(private val rows: RowStore) {
    private val mutex = Mutex()
    private val state = MutableStateFlow<House?>(null)

    /** null até a casa guardada ser lida. */
    val house: StateFlow<House?> = state.asStateFlow()

    suspend fun load(): House = mutex.withLock { state.value ?: read().also { state.value = it } }

    suspend fun applyPull(changes: SyncChangesDto): House = mutex.withLock {
        val base = if (changes.full) House() else state.value ?: read()
        val upserts = mutableListOf<StoredRow>()
        var house = syncedTables.fold(base.copy(cursor = changes.head)) { h, table -> table.merge(h, changes, upserts) }
        val deletes = changes.deleted.mapNotNull { deleted ->
            val table = syncedTables.firstOrNull { it.entity == deleted.entity } ?: return@mapNotNull null
            house = table.remove(house, deleted.id)
            deleted.entity to deleted.id
        }
        rows.write(changes.full, upserts, deletes, changes.head)
        state.value = house
        house
    }

    /** Esquece a casa, por exemplo ao entrar noutro servidor. */
    suspend fun clear() = mutex.withLock {
        rows.write(replaceAll = true, upserts = emptyList(), deletes = emptyList(), cursor = 0)
        state.value = House()
    }

    private suspend fun read(): House {
        val stored = rows.load()
        val byEntity = stored.rows.groupBy { it.entity }
        return syncedTables.fold(House(cursor = stored.cursor)) { h, table -> table.decode(h, byEntity[table.entity].orEmpty()) }
    }
}
