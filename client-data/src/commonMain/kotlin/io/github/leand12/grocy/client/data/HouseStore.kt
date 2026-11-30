package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.settings.SettingsDto
import io.github.leand12.grocy.sync.SyncChangesDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Uma linha sincronizada, guardada com o JSON da API tal como veio do pull. */
data class StoredRow(val entity: String, val id: String, val json: String)

// As definições da casa ficam guardadas como mais uma linha, sempre com o mesmo id.
private const val SETTINGS_ENTITY = "app_setting"
private const val SETTINGS_ID = "house"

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

    /** A outbox, pela ordem em que as alterações foram feitas. */
    suspend fun outbox(): List<PendingOp>

    suspend fun addToOutbox(op: PendingOp)

    suspend fun removeFromOutbox(opIds: Collection<String>)
}

class MemoryRowStore : RowStore {
    private var stored = StoredHouse(0, emptyList())
    private val pending = mutableListOf<PendingOp>()

    override suspend fun load() = stored

    override suspend fun write(replaceAll: Boolean, upserts: List<StoredRow>, deletes: List<Pair<String, String>>, cursor: Long) {
        val rows = (if (replaceAll) emptyMap() else stored.rows.associateBy { it.entity to it.id }).toMutableMap()
        upserts.forEach { rows[it.entity to it.id] = it }
        deletes.forEach { rows.remove(it) }
        stored = StoredHouse(cursor, rows.values.toList())
    }

    override suspend fun outbox(): List<PendingOp> = pending.toList()

    override suspend fun addToOutbox(op: PendingOp) {
        pending += op
    }

    override suspend fun removeFromOutbox(opIds: Collection<String>) {
        pending.removeAll { it.op.opId in opIds }
    }
}

/**
 * A casa que os ecrãs leem: a do último pull, com as alterações por enviar por cima (docs/clientes.md,
 * Como a casa fica guardada). Cada pull aplica-se de uma vez, primeiro no [RowStore] e depois em
 * [house], por isso nunca se vê meio pull; o que ainda está na outbox volta a aplicar-se por cima.
 */
class HouseStore(private val rows: RowStore) {
    private val mutex = Mutex()
    private val state = MutableStateFlow<House?>(null)
    private val pendingState = MutableStateFlow(0)

    /** A casa do servidor, sem as alterações por enviar. */
    private var base: House? = null
    private var pending: List<PendingOp> = emptyList()

    /** null até a casa guardada ser lida. */
    val house: StateFlow<House?> = state.asStateFlow()

    /** Quantas alterações estão por enviar. */
    val pendingCount: StateFlow<Int> = pendingState.asStateFlow()

    suspend fun load(): House = mutex.withLock { loaded() }

    suspend fun applyPull(changes: SyncChangesDto): House = mutex.withLock {
        val start = if (changes.full) House() else loaded().let { base!! }
        val upserts = mutableListOf(StoredRow(SETTINGS_ENTITY, SETTINGS_ID, ApiJson.encodeToString(SettingsDto.serializer(), changes.settings)))
        var next = syncedTables.fold(start.copy(cursor = changes.head, settings = changes.settings)) { h, table -> table.merge(h, changes, upserts) }
        val deletes = changes.deleted.mapNotNull { deleted ->
            val table = syncedTables.firstOrNull { it.entity == deleted.entity } ?: return@mapNotNull null
            next = table.remove(next, deleted.id)
            deleted.entity to deleted.id
        }
        rows.write(changes.full, upserts, deletes, changes.head)
        base = next
        publish()
    }

    /** Uma alteração feita no telemóvel: vai para a outbox e aparece logo na [house]. */
    suspend fun record(op: PendingOp): House = mutex.withLock {
        loaded()
        rows.addToOutbox(op)
        pending = pending + op
        publish()
    }

    suspend fun pending(): List<PendingOp> = mutex.withLock {
        loaded()
        pending
    }

    /** As ops que o servidor já recebeu saem da outbox, aceites ou recusadas: o pull seguinte traz o estado dele. */
    suspend fun sent(opIds: Collection<String>): House = mutex.withLock {
        loaded()
        rows.removeFromOutbox(opIds)
        pending = pending.filterNot { it.op.opId in opIds }
        publish()
    }

    /** Esquece a casa, por exemplo ao entrar noutro servidor. A outbox vai com ela: era para a outra casa. */
    suspend fun clear() = mutex.withLock {
        rows.write(replaceAll = true, upserts = emptyList(), deletes = emptyList(), cursor = 0)
        rows.removeFromOutbox(pending.map { it.op.opId })
        base = House()
        pending = emptyList()
        publish()
    }

    private suspend fun loaded(): House {
        base?.let { return state.value!! }
        val stored = rows.load()
        val byEntity = stored.rows.groupBy { it.entity }
        val settings = byEntity[SETTINGS_ENTITY]?.firstOrNull()?.let { ApiJson.decodeFromString(SettingsDto.serializer(), it.json) }
        val start = House(cursor = stored.cursor).let { if (settings != null) it.copy(settings = settings) else it }
        base = syncedTables.fold(start) { h, table -> table.decode(h, byEntity[table.entity].orEmpty()) }
        pending = rows.outbox()
        return publish()
    }

    private fun publish(): House {
        val visible = base!!.withPending(pending)
        state.value = visible
        pendingState.value = pending.size
        return visible
    }
}
