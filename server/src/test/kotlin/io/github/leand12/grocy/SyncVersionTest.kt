package io.github.leand12.grocy

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class SyncVersionTest {
    private val db = TestDatabase.fresh()

    @Test
    fun `as migrações deixam as unidades do sistema na versão 1`() {
        assertEquals(11L, db.long("SELECT count(*) FROM unit WHERE is_system"))
        assertEquals(1L, db.long("SELECT version FROM sync_state"))
        assertEquals(1L, db.long("SELECT count(DISTINCT version) FROM unit"))
    }

    @Test
    fun `uma transação recebe uma só versão`() {
        db.transaction(
            "INSERT INTO category (name) VALUES ('Laticínios')",
            "INSERT INTO store (name) VALUES ('Continente')",
            "INSERT INTO unit (name) VALUES ('pacote')",
            "UPDATE category SET sort_order = 1",
        )
        val version = db.long("SELECT version FROM sync_state")
        assertEquals(2L, version)
        assertEquals(
            listOf(version, version, version),
            listOf("category", "store", "unit WHERE name = 'pacote'").map { db.long("SELECT version FROM $it") },
        )
    }

    @Test
    fun `escritas concorrentes ficam com versões pela ordem do commit`() {
        db.connection.use { first ->
            first.autoCommit = false
            first.createStatement().use { it.execute("INSERT INTO store (name) VALUES ('A')") }

            val second = CompletableFuture.runAsync { db.sql("INSERT INTO store (name) VALUES ('B')") }
            Thread.sleep(500)
            assertFalse(second.isDone, "B devia esperar pelo commit de A")

            first.commit()
            second.get(5, TimeUnit.SECONDS)
        }
        assertTrue(
            db.long("SELECT version FROM store WHERE name = 'A'") < db.long("SELECT version FROM store WHERE name = 'B'"),
        )
    }

    @Test
    fun `atualizações por SET NULL também mudam a versão`() {
        db.sql("INSERT INTO category (id, name) VALUES ('01900000-0000-7000-8000-000000000001', 'Laticínios')")
        db.sql(
            """
            INSERT INTO product (name, dimension, display_unit_id, category_id, profile_key)
            VALUES ('Leite', 'volume', (SELECT id FROM unit WHERE code = 'l'), '01900000-0000-7000-8000-000000000001', 'after_open')
            """,
        )
        db.sql("DELETE FROM category")
        val head = db.long("SELECT version FROM sync_state")
        assertEquals(head, db.long("SELECT version FROM product"))
        assertEquals(head, db.long("SELECT version FROM sync_tombstone WHERE entity = 'category'"))
    }
}
