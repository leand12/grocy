package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.sync.SyncOp
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class RoomRowStoreTest {

    private fun file(): String = Files.createTempDirectory("grocy-room-").resolve("house.db").toString()

    @Test
    fun `o que se escreve fica no ficheiro e volta noutro arranque`() = runTest {
        val path = file()
        val first = houseDatabase(path)
        RoomRowStore(first).write(
            replaceAll = true,
            upserts = listOf(StoredRow("location", "a", """{"id":"a","name":"Frigorífico","sortOrder":0}""")),
            deletes = emptyList(),
            cursor = 12,
        )
        first.close()

        val stored = RoomRowStore(houseDatabase(path)).load()
        assertEquals(12, stored.cursor)
        assertEquals(listOf(StoredRow("location", "a", """{"id":"a","name":"Frigorífico","sortOrder":0}""")), stored.rows)
    }

    @Test
    fun `apagar e substituir tudo numa só escrita`() = runTest {
        val rows = RoomRowStore(houseDatabase())
        rows.write(true, listOf(StoredRow("location", "a", "{}"), StoredRow("store", "s", "{}")), emptyList(), 1)
        rows.write(false, listOf(StoredRow("location", "b", "{}")), listOf("store" to "s"), 2)
        assertEquals(setOf("a", "b"), rows.load().rows.map { it.id }.toSet())

        rows.write(true, listOf(StoredRow("location", "c", "{}")), emptyList(), 3)
        assertEquals(StoredHouse(3, listOf(StoredRow("location", "c", "{}"))), rows.load())
    }

    @Test
    fun `a outbox guarda a ordem e sai pelo id da op`() = runTest {
        val rows = RoomRowStore(houseDatabase())
        val ops = (1..3).map { PendingOp(SyncOp("op$it", "shopping_list_item", "i", "001764417600000:0000$it:phone"), "me") }
        ops.forEach { rows.addToOutbox(it) }
        rows.removeFromOutbox(listOf("op2"))

        assertEquals(listOf(ops[0], ops[2]), rows.outbox())
    }

    @Test
    fun `uma base sem formato conhecido começa do zero`() = runTest {
        val db = houseDatabase()
        db.rows().upsert(listOf(SyncedRowEntity("location", "a", "{}")))
        db.rows().setMeta(MetaEntity("cursor", "40"))

        assertEquals(StoredHouse(0, emptyList()), RoomRowStore(db).load())
    }

    @Test
    fun `uma casa de um formato anterior esquece-se, mas a outbox fica`() = runTest {
        val db = houseDatabase()
        // Antes da V10, uma regra podia ser de uma categoria, e o produto vinha a NULL: já não se lê.
        val categoryRule = """{"id":"r","productId":null,"categoryId":"c","event":"open","days":2}"""
        db.rows().upsert(listOf(SyncedRowEntity("due_rule", "r", categoryRule)))
        db.rows().setMeta(MetaEntity("cursor", "40"))
        db.rows().setMeta(MetaEntity("format", "1"))
        val rows = RoomRowStore(db)
        val op = PendingOp(SyncOp("op1", "shopping_list_item", "i", "001764417600000:00001:phone"), "me")
        rows.addToOutbox(op)

        assertEquals(StoredHouse(0, emptyList()), rows.load())
        assertEquals(listOf(op), rows.outbox())
    }
}
