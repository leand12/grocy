package io.github.leand12.grocy

import io.github.leand12.grocy.auth.DeviceLoginRequest
import io.github.leand12.grocy.auth.DeviceLoginResponse
import io.github.leand12.grocy.auth.NewUserRequest
import io.github.leand12.grocy.auth.SESSION_COOKIE
import io.github.leand12.grocy.auth.SetupRequest
import io.github.leand12.grocy.auth.UserDto
import io.github.leand12.grocy.auth.WebLoginRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.setCookie
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Assertions.assertEquals
import javax.sql.DataSource

const val SETUP_CODE = "ABCD-EFGH-JKMN-PQRS"
const val PASSWORD = "cavalo correto bateria agrafo"

/** Servidor de teste com uma base nova e um cliente JSON. */
fun apiTest(trustProxyHeaders: Boolean = false, block: suspend ApiTest.() -> Unit) = testApplication {
    val dataSource = TestDatabase.fresh()
    val db = Database.dsl(dataSource)
    application { module(db, Services(db, setupCode = SETUP_CODE), trustProxyHeaders) }
    ApiTest(createClient { install(ContentNegotiation) { json() } }, dataSource).block()
}

class ApiTest(val client: HttpClient, val db: DataSource) {

    suspend fun setup(username: String = "leandro", password: String = PASSWORD): HttpResponse =
        client.post("/api/v1/setup") { json(SetupRequest(SETUP_CODE, username, username.capitalize(), password)) }

    suspend fun login(username: String = "leandro", password: String = PASSWORD, device: String = "Pixel"): HttpResponse =
        client.post("/api/v1/auth/login") { json(DeviceLoginRequest(username, password, device)) }

    suspend fun deviceLogin(username: String = "leandro", password: String = PASSWORD, device: String = "Pixel"): DeviceLoginResponse {
        val response = login(username, password, device)
        assertEquals(HttpStatusCode.OK, response.status)
        return response.body()
    }

    /** Cria o primeiro utilizador e devolve um token de dispositivo dele. */
    suspend fun firstUserToken(): String {
        assertEquals(HttpStatusCode.Created, setup().status)
        return deviceLogin().token
    }

    suspend fun createUser(token: String, username: String, password: String = PASSWORD): HttpResponse =
        client.post("/api/v1/users") { bearer(token); json(NewUserRequest(username, username.capitalize(), password)) }

    suspend fun createdUser(token: String, username: String): UserDto =
        createUser(token, username).also { assertEquals(HttpStatusCode.Created, it.status) }.body()

    suspend fun webLogin(userAgent: String = "Firefox de teste"): HttpResponse =
        client.post("/api/v1/auth/web/login") {
            json(WebLoginRequest("leandro", PASSWORD))
            header(HttpHeaders.UserAgent, userAgent)
        }

    suspend fun me(token: String): HttpResponse = client.get("/api/v1/auth/me") { bearer(token) }

    private fun String.capitalize() = replaceFirstChar { it.uppercase() }
}

// reified: o Ktor precisa do tipo concreto para escolher o serializador.
inline fun <reified T> HttpRequestBuilder.json(body: T) {
    contentType(ContentType.Application.Json)
    setBody(body)
}

fun HttpRequestBuilder.bearer(token: String) = header(HttpHeaders.Authorization, "Bearer $token")

fun HttpRequestBuilder.session(value: String) = header(HttpHeaders.Cookie, "$SESSION_COOKIE=$value")

fun HttpResponse.sessionCookie(): String = setCookie().single { it.name == SESSION_COOKIE }.value

/** A resposta é um erro da API com este estado e este código. */
suspend fun assertError(status: HttpStatusCode, code: String, response: HttpResponse) {
    assertEquals(status, response.status, response.bodyAsText())
    assertEquals(code, response.body<ApiError>().code)
}
