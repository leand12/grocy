package io.github.leand12.grocy.client.data

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.github.leand12.grocy.sync.SyncOp
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * As migrações da base do telemóvel (docs/clientes.md, Migrações): uma base de qualquer versão desde
 * [HouseDatabase.FIRST_MIGRATED] chega à atual sem perder a outbox. Os esquemas antigos vêm de
 * `client-data/schemas`, que o Room escreve ao compilar.
 */
class HouseMigrationsTest {

    private val schemas = Path.of(System.getProperty("room.schemas"))

    private fun file(): Path = Files.createTempDirectory("grocy-room-").resolve("house.db")

    private fun helper(path: Path) = MigrationTestHelper(
        schemaDirectoryPath = schemas,
        databasePath = path,
        driver = BundledSQLiteDriver(),
        databaseClass = HouseDatabase::class,
        databaseFactory = { HouseDatabaseConstructor.initialize() },
    )

    private val pending = PendingOp(SyncOp("op1", "shopping_list_item", "i", "001764417600000:00001:phone"), "me")

    @Test
    fun `cada versão migra até à atual, com a casa e a outbox intactas`() = runTest {
        for (version in HouseDatabase.FIRST_MIGRATED..HouseDatabase.VERSION) {
            val path = file()
            val helper = helper(path)
            // As linhas escrevem-se como eram nessa versão. Uma migração que mude estas tabelas muda também isto.
            helper.createDatabase(version).apply {
                execSQL("""INSERT INTO synced_row (entity, id, json) VALUES ('location', 'a', '{}')""")
                execSQL("""INSERT INTO meta (`key`, value) VALUES ('cursor', '40'), ('format', '${RoomRowStore.FORMAT}')""")
                val json = ApiJson.encodeToString(PendingOp.serializer(), pending).replace("'", "''")
                execSQL("""INSERT INTO outbox (opId, json) VALUES ('op1', '$json')""")
                close()
            }
            // O Room confere que as migrações dão exatamente o esquema da versão atual.
            helper.runMigrationsAndValidate(HouseDatabase.VERSION, HOUSE_MIGRATIONS).close()

            val db = houseDatabase(path.toString())
            val rows = RoomRowStore(db)
            assertEquals(StoredHouse(40, listOf(StoredRow("location", "a", "{}"))), rows.load(), "versão $version")
            assertEquals(listOf(pending), rows.outbox(), "versão $version")
            db.close()
        }
    }

    @Test
    fun `uma base de desenvolvimento, antes da primeira com migrações, apaga-se`() = runTest {
        val path = file()
        BundledSQLiteDriver().open(path.toString()).apply {
            execSQL("CREATE TABLE antiga (x INTEGER)")
            execSQL("PRAGMA user_version = ${HouseDatabase.FIRST_MIGRATED - 1}")
            close()
        }

        val db = houseDatabase(path.toString())
        assertEquals(StoredHouse(0, emptyList()), RoomRowStore(db).load())
        assertEquals(emptyList(), RoomRowStore(db).outbox())
        db.close()
    }
}
