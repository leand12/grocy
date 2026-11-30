package io.github.leand12.grocy

import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

class WebAppTest {

    private fun webDir(): Path = Files.createTempDirectory("grocy-web-").also {
        Files.writeString(it.resolve("index.html"), "<!doctype html><title>Cozinha</title>")
        Files.writeString(it.resolve("client.js"), "// app")
        Files.write(it.resolve("0123456789abcdef0123.wasm"), byteArrayOf(0, 97, 115, 109))
    }

    @Test
    fun `serve a app web na raiz`() = apiTest(webDir = webDir()) {
        val response = client.get("/")
        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("<title>Cozinha</title>"))
    }

    @Test
    fun `um caminho que não é ficheiro recebe o index html`() = apiTest(webDir = webDir()) {
        assertTrue(client.get("/plano").bodyAsText().contains("<title>Cozinha</title>"))
    }

    @Test
    fun `o wasm com hash fica em cache e o resto é confirmado a cada visita`() = apiTest(webDir = webDir()) {
        val wasm = client.get("/0123456789abcdef0123.wasm")
        assertEquals(ContentType.parse("application/wasm"), wasm.contentType()?.withoutParameters())
        assertEquals("max-age=31536000, public", wasm.headers[HttpHeaders.CacheControl])
        assertEquals("no-cache", client.get("/client.js").headers[HttpHeaders.CacheControl])
    }

    @Test
    fun `uma rota da API que não existe responde em JSON e não com a app`() = apiTest(webDir = webDir()) {
        val api = client.get("/api/v1/nao-existe")
        assertEquals(HttpStatusCode.NotFound, api.status)
        assertEquals("route_not_found", api.body<ApiError>().code)
        assertEquals(HttpStatusCode.NotFound, client.get("/sync/nao-existe").status)
    }

    @Test
    fun `sem WEB_DIR só há a API`() = apiTest {
        assertEquals(HttpStatusCode.NotFound, client.get("/").status)
    }
}
