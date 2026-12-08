package io.github.leand12.grocy

import io.github.leand12.grocy.settings.SettingsDto
import io.github.leand12.grocy.sync.SyncChangesDto
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SettingsTest {

    @Test
    fun `as definições começam com os valores por omissão e gravam-se inteiras`() = loggedInTest {
        assertEquals(SettingsDto(dueSoonDays = 5), get("/settings").body<SettingsDto>())

        val response = put("/settings", SettingsDto(dueSoonDays = 7))
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(SettingsDto(dueSoonDays = 7), response.body<SettingsDto>())
        assertEquals(SettingsDto(dueSoonDays = 7), get("/settings").body<SettingsDto>())
    }

    @Test
    fun `os dias de aviso vão de 1 a 30`() = loggedInTest {
        assertError(HttpStatusCode.BadRequest, "invalid_value", put("/settings", SettingsDto(dueSoonDays = 0)))
        assertError(HttpStatusCode.BadRequest, "invalid_value", put("/settings", SettingsDto(dueSoonDays = 31)))
        assertEquals(HttpStatusCode.OK, put("/settings", SettingsDto(dueSoonDays = 30)).status)
    }

    @Test
    fun `vêm inteiras em cada pull, mesmo sem nada de novo`() = loggedInTest {
        val head = pull(0).head
        put("/settings", SettingsDto(dueSoonDays = 3))

        val changes = pull(head)
        assertEquals(head, changes.head)
        assertEquals(SettingsDto(dueSoonDays = 3), changes.settings)
    }

    private suspend fun LoggedInApi.pull(since: Long): SyncChangesDto = client.get("/sync?since=$since") { bearer(token) }.body()
}
