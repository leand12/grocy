package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.UnitDto
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ApplicationTest {
    private val db = Database.dsl(TestDatabase.fresh())

    @Test
    fun `health responde ok`() = testApplication {
        application { module(db) }
        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(Health("ok"), Json.decodeFromString<Health>(response.bodyAsText()))
    }

    @Test
    fun `lista as unidades do sistema pela ordem definida`() = testApplication {
        application { module(db) }
        val response = client.get("/api/v1/units")
        assertEquals(HttpStatusCode.OK, response.status)

        val units = Json.decodeFromString<List<UnitDto>>(response.bodyAsText())
        assertEquals(listOf("g", "kg", "ml", "cl", "dl", "l", "tsp", "tbsp", "cup", "pc", "dozen"), units.map { it.code })
        assertEquals(listOf("g", "ml", "pc"), units.filter { it.isBase }.map { it.code })
        assertEquals("1000", units.single { it.code == "kg" }.toBase)
        assertEquals("15", units.single { it.code == "tbsp" }.toBase)
    }
}
