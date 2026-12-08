package io.github.leand12.grocy

import io.github.leand12.grocy.auth.ChangePasswordRequest
import io.github.leand12.grocy.auth.DisabledRequest
import io.github.leand12.grocy.auth.MeResponse
import io.github.leand12.grocy.auth.PasswordHasher
import io.github.leand12.grocy.auth.SetupRequest
import io.github.leand12.grocy.auth.SetupStatus
import io.github.leand12.grocy.auth.TokenDto
import io.github.leand12.grocy.auth.UserDto
import io.github.leand12.grocy.auth.WebLoginRequest
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AuthTest {

    @Test
    fun `a configuração inicial cria o primeiro utilizador uma só vez`() = apiTest {
        assertEquals(SetupStatus(required = true), client.get("/api/v1/setup").body<SetupStatus>())

        val wrongCode = client.post("/api/v1/setup") { json(SetupRequest("ZZZZ-ZZZZ-ZZZZ-ZZZZ", "leandro", "Leandro", PASSWORD)) }
        assertError(HttpStatusCode.Forbidden, "invalid_setup_code", wrongCode)

        // O código serve sem hífenes e em minúsculas; o nome de utilizador fica em minúsculas
        val created = client.post("/api/v1/setup") {
            json(SetupRequest(SETUP_CODE.lowercase().replace("-", ""), " Leandro ", "Leandro", PASSWORD))
        }
        assertEquals(HttpStatusCode.Created, created.status)
        assertEquals("leandro", created.body<UserDto>().username)

        assertEquals(SetupStatus(required = false), client.get("/api/v1/setup").body<SetupStatus>())
        assertError(HttpStatusCode.Conflict, "setup_done", setup(username = "outro"))
    }

    @Test
    fun `o login de dispositivo devolve um token que só fica guardado como hash`() = apiTest {
        setup()
        val login = deviceLogin()
        assertEquals(43, login.token.length)

        val me = me(login.token)
        assertEquals(HttpStatusCode.OK, me.status)
        assertEquals(MeResponse(login.user, login.tokenId, "device"), me.body<MeResponse>())
        assertEquals(
            1L,
            db.long("SELECT count(*) FROM auth_token WHERE token_hash = sha256('${login.token}') AND expires_at IS NULL"),
        )
    }

    @Test
    fun `password errada e utilizador inexistente dão a mesma resposta`() = apiTest {
        setup()
        val wrongPassword = login(password = "outra password qualquer")
        val unknownUser = login(username = "ninguem")
        assertError(HttpStatusCode.Unauthorized, "invalid_credentials", wrongPassword)
        assertEquals(wrongPassword.status, unknownUser.status)
        assertEquals(wrongPassword.bodyAsText(), unknownUser.bodyAsText())
    }

    @Test
    fun `a API exige um token válido, exceto health, setup e login`() = apiTest {
        val token = firstUserToken()
        val anonymous = client.get("/api/v1/units")
        assertEquals(HttpStatusCode.Unauthorized, anonymous.status)
        assertTrue(anonymous.headers[HttpHeaders.WWWAuthenticate]!!.startsWith("Bearer"))
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/units") { bearer("token-inventado") }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/units") { header(HttpHeaders.Authorization, "lixo") }.status)
        assertEquals(HttpStatusCode.OK, client.get("/api/v1/units") { bearer(token) }.status)
        assertEquals(HttpStatusCode.OK, client.get("/health").status)
    }

    @Test
    fun `a sessão web usa um cookie HttpOnly e SameSite=Strict`() = apiTest {
        setup()
        val login = webLogin()
        assertEquals(HttpStatusCode.OK, login.status)
        val header = login.headers[HttpHeaders.SetCookie]!!
        assertTrue("HttpOnly" in header && "SameSite=Strict" in header && "Path=/" in header, header)
        assertFalse("Secure" in header, "sem HTTPS o cookie não pode ser Secure: $header")

        val cookie = login.sessionCookie()
        assertEquals("web", client.get("/api/v1/auth/me") { session(cookie) }.body<MeResponse>().kind)
        assertEquals(
            1L,
            db.long(
                """
                SELECT count(*) FROM auth_token
                WHERE kind = 'web' AND name = 'Firefox de teste' AND expires_at > now() + interval '29 days'
                """,
            ),
        )

        val logout = client.post("/api/v1/auth/logout") { session(cookie) }
        assertEquals(HttpStatusCode.NoContent, logout.status)
        assertTrue("Max-Age=0" in logout.headers[HttpHeaders.SetCookie]!!)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/auth/me") { session(cookie) }.status)
    }

    @Test
    fun `atrás do proxy o cookie de sessão é Secure`() = apiTest(trustProxyHeaders = true) {
        setup()
        val login = client.post("/api/v1/auth/web/login") {
            json(WebLoginRequest("leandro", PASSWORD))
            header("X-Forwarded-Proto", "https")
        }
        assertTrue("Secure" in login.headers[HttpHeaders.SetCookie]!!)
    }

    @Test
    fun `uma sessão web expirada deixa de autenticar`() = apiTest {
        setup()
        val cookie = webLogin().sessionCookie()
        db.sql("UPDATE auth_token SET expires_at = now() - interval '1 minute' WHERE kind = 'web'")
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/auth/me") { session(cookie) }.status)
    }

    @Test
    fun `a sessão web guarda o User-Agent inteiro, e o nome de um dispositivo fica nos 100 caracteres`() = apiTest {
        val phone = firstUserToken()
        val edge = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0"
        webLogin(edge)
        deviceLogin(device = "x".repeat(150))

        val names = client.get("/api/v1/auth/tokens") { bearer(phone) }.body<List<TokenDto>>().map { it.name }
        assertEquals(listOf("Pixel", edge, "x".repeat(100)), names)
    }

    @Test
    fun `revogar um dispositivo`() = apiTest {
        val phone = firstUserToken()
        val tablet = deviceLogin(device = "Tablet")

        val tokens = client.get("/api/v1/auth/tokens") { bearer(phone) }.body<List<TokenDto>>()
        assertEquals(listOf("Pixel" to true, "Tablet" to false), tokens.map { it.name to it.current })

        assertEquals(HttpStatusCode.NoContent, client.delete("/api/v1/auth/tokens/${tablet.tokenId}") { bearer(phone) }.status)
        assertEquals(HttpStatusCode.Unauthorized, me(tablet.token).status)
        assertEquals(listOf("Pixel"), client.get("/api/v1/auth/tokens") { bearer(phone) }.body<List<TokenDto>>().map { it.name })
        assertError(HttpStatusCode.NotFound, "token_not_found", client.delete("/api/v1/auth/tokens/${tablet.tokenId}") { bearer(phone) })
    }

    @Test
    fun `não se revogam tokens de outra pessoa`() = apiTest {
        val mine = firstUserToken()
        createdUser(mine, "ana")
        val hers = deviceLogin(username = "ana")
        assertError(HttpStatusCode.NotFound, "token_not_found", client.delete("/api/v1/auth/tokens/${hers.tokenId}") { bearer(mine) })
        assertEquals(HttpStatusCode.OK, me(hers.token).status)
    }

    @Test
    fun `mudar a password revoga os outros tokens`() = apiTest {
        val phone = firstUserToken()
        val tablet = deviceLogin(device = "Tablet").token
        val newPassword = "nova password segura"

        assertError(
            HttpStatusCode.Forbidden,
            "wrong_password",
            client.put("/api/v1/auth/password") { bearer(phone); json(ChangePasswordRequest("errada!!", newPassword)) },
        )
        assertError(
            HttpStatusCode.BadRequest,
            "weak_password",
            client.put("/api/v1/auth/password") { bearer(phone); json(ChangePasswordRequest(PASSWORD, "curta")) },
        )
        val changed = client.put("/api/v1/auth/password") { bearer(phone); json(ChangePasswordRequest(PASSWORD, newPassword)) }
        assertEquals(HttpStatusCode.NoContent, changed.status)

        assertEquals(HttpStatusCode.OK, me(phone).status)
        assertEquals(HttpStatusCode.Unauthorized, me(tablet).status)
        assertEquals(HttpStatusCode.Unauthorized, login().status)
        assertEquals(HttpStatusCode.OK, login(password = newPassword).status)
    }

    @Test
    fun `o login refaz o hash criado com parâmetros antigos`() = apiTest {
        setup()
        val oldHash = PasswordHasher(memoryKiB = 8_192, iterations = 3).hash(PASSWORD)
        db.sql("UPDATE user_password SET hash = '$oldHash'")
        deviceLogin()
        assertTrue((db.value("SELECT hash FROM user_password") as String).startsWith("\$argon2id\$v=19\$m=19456,t=2,p=1\$"))
    }

    @Test
    fun `criar utilizadores valida os dados`() = apiTest {
        val token = firstUserToken()
        assertEquals("ana", createdUser(token, "ana").username)

        assertError(HttpStatusCode.Conflict, "username_taken", createUser(token, "ANA"))
        assertError(HttpStatusCode.BadRequest, "invalid_username", createUser(token, "a"))
        assertError(HttpStatusCode.BadRequest, "invalid_username", createUser(token, "joão"))
        assertError(HttpStatusCode.BadRequest, "weak_password", createUser(token, "rui", password = "curta"))
        assertError(
            HttpStatusCode.BadRequest,
            "bad_request",
            client.post("/api/v1/users") {
                bearer(token)
                contentType(ContentType.Application.Json)
                setBody("""{"username": "rui"}""")
            },
        )
        assertEquals(listOf("ana", "leandro"), client.get("/api/v1/users") { bearer(token) }.body<List<UserDto>>().map { it.username })
    }

    @Test
    fun `desativar um utilizador corta-lhe o acesso`() = apiTest {
        val mine = firstUserToken()
        val ana = createdUser(mine, "ana")
        val hers = deviceLogin(username = "ana").token

        val disabled = client.put("/api/v1/users/${ana.id}/disabled") { bearer(mine); json(DisabledRequest(true)) }
        assertTrue(disabled.body<UserDto>().disabled)
        assertEquals(HttpStatusCode.Unauthorized, me(hers).status)
        assertEquals(HttpStatusCode.Unauthorized, login(username = "ana").status)

        val myId = me(mine).body<MeResponse>().user.id
        assertError(
            HttpStatusCode.BadRequest,
            "cannot_disable_self",
            client.put("/api/v1/users/$myId/disabled") { bearer(mine); json(DisabledRequest(true)) },
        )

        client.put("/api/v1/users/${ana.id}/disabled") { bearer(mine); json(DisabledRequest(false)) }
        assertEquals(HttpStatusCode.OK, login(username = "ana").status)
        // Reativar não devolve os tokens antigos
        assertEquals(HttpStatusCode.Unauthorized, me(hers).status)
    }

    @Test
    fun `o login tem limite de tentativas`() = apiTest {
        setup() // conta para o mesmo limite
        repeat(9) { assertEquals(HttpStatusCode.Unauthorized, login(password = "tentativa $it errada").status) }
        val limited = login()
        assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        assertTrue(limited.headers[HttpHeaders.RetryAfter] != null, "falta Retry-After")
    }

}
