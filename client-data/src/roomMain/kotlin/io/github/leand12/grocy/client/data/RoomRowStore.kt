package io.github.leand12.grocy.client.data

import androidx.room3.ConstructedBy
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.Upsert
import androidx.room3.migration.Migration
import androidx.room3.withWriteTransaction

@Entity(tableName = "synced_row", primaryKeys = ["entity", "id"])
data class SyncedRowEntity(val entity: String, val id: String, val json: String)

@Entity(tableName = "meta")
data class MetaEntity(@PrimaryKey val key: String, val value: String)

/** Uma alteração por enviar; [seq] guarda a ordem em que foram feitas. */
@Entity(tableName = "outbox")
data class OutboxEntity(@PrimaryKey(autoGenerate = true) val seq: Long = 0, val opId: String, val json: String)

@Dao
interface RowDao {
    @Query("SELECT * FROM synced_row")
    suspend fun all(): List<SyncedRowEntity>

    @Upsert
    suspend fun upsert(rows: List<SyncedRowEntity>)

    @Query("DELETE FROM synced_row WHERE entity = :entity AND id = :id")
    suspend fun delete(entity: String, id: String)

    @Query("DELETE FROM synced_row")
    suspend fun deleteAll()

    @Query("SELECT value FROM meta WHERE `key` = :key")
    suspend fun meta(key: String): String?

    @Upsert
    suspend fun setMeta(meta: MetaEntity)

    @Query("SELECT * FROM outbox ORDER BY seq")
    suspend fun outbox(): List<OutboxEntity>

    @Insert
    suspend fun addToOutbox(op: OutboxEntity)

    @Query("DELETE FROM outbox WHERE opId IN (:opIds)")
    suspend fun removeFromOutbox(opIds: List<String>)
}

/**
 * A base do telemóvel (docs/clientes.md, Migrações). A outbox só existe aqui, por isso uma versão nova
 * nunca apaga a base: mudar as tabelas sobe [HouseDatabase.VERSION] e leva uma migração, em
 * `autoMigrations` ou em [HOUSE_MIGRATIONS], e um teste em `HouseMigrationsTest`. O esquema de cada
 * versão fica em `client-data/schemas`.
 */
@Database(entities = [SyncedRowEntity::class, MetaEntity::class, OutboxEntity::class], version = HouseDatabase.VERSION)
@ConstructedBy(HouseDatabaseConstructor::class)
abstract class HouseDatabase : RoomDatabase() {
    abstract fun rows(): RowDao

    companion object {
        const val VERSION = 3

        /**
         * A primeira versão com migrações. As anteriores apagam-se: as de desenvolvimento, e a 2, que era de
         * uma casa anterior à hierarquia do catálogo (docs/clientes.md, Migrações).
         */
        const val FIRST_MIGRATED = 3
    }
}

/** As migrações escritas à mão, para o que o Room não consegue migrar sozinho. */
val HOUSE_MIGRATIONS: List<Migration> = emptyList()

/** O mesmo em todas as plataformas: as migrações, e apagar só as versões de desenvolvimento. */
fun RoomDatabase.Builder<HouseDatabase>.withMigrations(): RoomDatabase.Builder<HouseDatabase> =
    addMigrations(*HOUSE_MIGRATIONS.toTypedArray())
        .fallbackToDestructiveMigrationFrom(dropAllTables = true, *(1 until HouseDatabase.FIRST_MIGRATED).toList().toIntArray())

// O Room gera a implementação para cada plataforma.
@Suppress("KotlinNoActualForExpect")
expect object HouseDatabaseConstructor : RoomDatabaseConstructor<HouseDatabase> {
    override fun initialize(): HouseDatabase
}

/**
 * A casa guardada no Room, no telemóvel. [FORMAT] muda quando o JSON guardado deixa de ser legível
 * pela versão nova da app: nesse caso a casa é esquecida e o pull seguinte descarrega tudo. O 2 veio com a
 * V10 do servidor, em que as regras deixaram de poder ser de uma categoria, e o 3 com a V11, em que os lotes
 * passaram a ter o sítio em vez da localização (docs/clientes.md, Migrações).
 */
class RoomRowStore(private val db: HouseDatabase) : RowStore {
    private val dao = db.rows()

    override suspend fun load(): StoredHouse = db.withWriteTransaction {
        if (dao.meta(FORMAT_KEY) != FORMAT) {
            dao.deleteAll()
            dao.setMeta(MetaEntity(CURSOR_KEY, "0"))
            dao.setMeta(MetaEntity(FORMAT_KEY, FORMAT))
        }
        StoredHouse(dao.meta(CURSOR_KEY)?.toLong() ?: 0, dao.all().map { StoredRow(it.entity, it.id, it.json) })
    }

    override suspend fun write(replaceAll: Boolean, upserts: List<StoredRow>, deletes: List<Pair<String, String>>, cursor: Long) {
        db.withWriteTransaction {
            if (replaceAll) dao.deleteAll()
            dao.upsert(upserts.map { SyncedRowEntity(it.entity, it.id, it.json) })
            deletes.forEach { (entity, id) -> dao.delete(entity, id) }
            dao.setMeta(MetaEntity(CURSOR_KEY, cursor.toString()))
            dao.setMeta(MetaEntity(FORMAT_KEY, FORMAT))
        }
    }

    override suspend fun outbox(): List<PendingOp> = dao.outbox().map { ApiJson.decodeFromString(PendingOp.serializer(), it.json) }

    override suspend fun addToOutbox(op: PendingOp) {
        dao.addToOutbox(OutboxEntity(opId = op.op.opId, json = ApiJson.encodeToString(PendingOp.serializer(), op)))
    }

    override suspend fun removeFromOutbox(opIds: Collection<String>) {
        if (opIds.isNotEmpty()) dao.removeFromOutbox(opIds.toList())
    }

    internal companion object {
        const val FORMAT = "3"
        private const val FORMAT_KEY = "format"
        private const val CURSOR_KEY = "cursor"
    }
}
