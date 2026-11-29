package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.UnitDto
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ApplicationTest {

    @Test
    fun `health responde ok sem autenticação`() = apiTest {
        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(Health("ok"), response.body<Health>())
    }

    @Test
    fun `lista as unidades do sistema pela ordem definida`() = apiTest {
        val token = firstUserToken()
        val units = client.get("/api/v1/units") { bearer(token) }.body<List<UnitDto>>()

        assertEquals(listOf("g", "kg", "ml", "cl", "dl", "l", "tsp", "tbsp", "cup", "pc", "dozen"), units.map { it.code })
        assertEquals(listOf("g", "ml", "pc"), units.filter { it.isBase }.map { it.code })
        assertEquals("1000", units.single { it.code == "kg" }.toBase)
        assertEquals("15", units.single { it.code == "tbsp" }.toBase)
    }
}
