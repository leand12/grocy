package io.github.leand12.grocy.auth

import io.ktor.http.auth.HttpAuthHeader
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.bearer
import io.ktor.server.auth.parseAuthorizationHeader
import io.ktor.server.auth.principal

const val TOKEN_AUTH = "token"
const val SESSION_COOKIE = "session"

/**
 * Um só fornecedor para os dois tipos de token: `Authorization: Bearer …` (Android) ou o cookie
 * de sessão (web). Em ambos os casos o valor é validado contra auth_token.
 */
fun Application.installAuthentication(auth: AuthService) {
    install(Authentication) {
        bearer(TOKEN_AUTH) {
            authHeader { call ->
                runCatching { call.request.parseAuthorizationHeader() }.getOrNull()
                    ?: call.request.cookies[SESSION_COOKIE]?.let { HttpAuthHeader.Single("Bearer", it) }
            }
            authenticate { credential -> auth.authenticate(credential.token) }
        }
    }
}

/** Dentro de `authenticate(TOKEN_AUTH)` há sempre utilizador. */
val ApplicationCall.user: UserPrincipal
    get() = principal<UserPrincipal>() ?: error("rota sem authenticate(TOKEN_AUTH)")
