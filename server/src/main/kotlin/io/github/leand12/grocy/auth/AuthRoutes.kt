package io.github.leand12.grocy.auth

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.enums.AuthTokenKind
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import java.util.UUID

/** Limite partilhado pelas rotas que verificam passwords ou códigos (ver Application.module). */
val LOGIN_RATE_LIMIT = RateLimitName("login")

fun Route.authRoutes(auth: AuthService, users: UserService, setup: SetupService) {
    route("/setup") {
        get { call.respond(SetupStatus(required = setup.required())) }
        rateLimit(LOGIN_RATE_LIMIT) {
            post { call.respond(HttpStatusCode.Created, setup.complete(call.receive<SetupRequest>())) }
        }
    }

    route("/auth") {
        rateLimit(LOGIN_RATE_LIMIT) {
            post("/login") {
                val request = call.receive<DeviceLoginRequest>()
                val issued = auth.login(request.username, request.password, AuthTokenKind.device, request.deviceName)
                call.respond(DeviceLoginResponse(issued.token, issued.id.toString(), users.get(issued.userId)))
            }
            post("/web/login") {
                val request = call.receive<WebLoginRequest>()
                val browser = call.request.headers[HttpHeaders.UserAgent] ?: "Navegador"
                val issued = auth.login(request.username, request.password, AuthTokenKind.web, browser)
                call.setSessionCookie(issued.token)
                call.respond(MeResponse(users.get(issued.userId), issued.id.toString(), AuthTokenKind.web.literal))
            }
        }

        authenticate(TOKEN_AUTH) {
            get("/me") {
                val principal = call.user
                call.respond(MeResponse(users.get(principal.userId), principal.tokenId.toString(), principal.kind.literal))
            }
            post("/logout") {
                auth.logout(call.user)
                if (call.user.kind == AuthTokenKind.web) call.setSessionCookie(null)
                call.respond(HttpStatusCode.NoContent)
            }
            get("/tokens") { call.respond(auth.tokens(call.user)) }
            delete("/tokens/{id}") {
                auth.revoke(call.user.userId, call.uuidParameter("id"))
                call.respond(HttpStatusCode.NoContent)
            }
            put("/password") {
                val request = call.receive<ChangePasswordRequest>()
                auth.changePassword(call.user, request.currentPassword, request.newPassword)
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}

/** Gestão de utilizadores; tem de estar dentro de `authenticate(TOKEN_AUTH)`. */
fun Route.userRoutes(users: UserService) {
    route("/users") {
        get { call.respond(users.list()) }
        post { call.respond(HttpStatusCode.Created, users.create(call.receive<NewUserRequest>())) }
        put("/{id}/disabled") {
            val request = call.receive<DisabledRequest>()
            call.respond(users.setDisabled(call.user.userId, call.uuidParameter("id"), request.disabled))
        }
    }
}

/**
 * HttpOnly: o JavaScript não lê o cookie. SameSite=Strict: pedidos iniciados por outros sites não o
 * levam, o que protege contra CSRF; a app web é servida do mesmo sítio, por isso não perde nada.
 * Secure só por HTTPS (atrás do ingress, com TRUST_PROXY_HEADERS).
 */
private fun ApplicationCall.setSessionCookie(token: String?) {
    response.cookies.append(
        Cookie(
            name = SESSION_COOKIE,
            value = token.orEmpty(),
            encoding = CookieEncoding.RAW,
            maxAge = if (token == null) 0 else AuthService.SESSION_DAYS * 24 * 60 * 60,
            path = "/",
            secure = request.origin.scheme == "https",
            httpOnly = true,
            extensions = mapOf("SameSite" to "Strict"),
        ),
    )
}

private fun ApplicationCall.uuidParameter(name: String): UUID =
    parameters[name]?.let { runCatching { UUID.fromString(it) }.getOrNull() }
        ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_id", "Identificador inválido")
