package io.github.leand12.grocy.sync

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.auth.user
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route

/** Fora de /api/v1: é o protocolo dos telemóveis, e não uma API de recursos. */
fun Route.syncRoutes(sync: SyncService) {
    route("/sync") {
        get {
            val since = call.request.queryParameters["since"]?.let {
                it.toLongOrNull() ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_value", "'since' tem de ser um número")
            }
            call.respond(sync.changes(since ?: 0))
        }
        post("/push") { call.respond(sync.push(call.user, call.receive<PushInput>())) }
    }
}
