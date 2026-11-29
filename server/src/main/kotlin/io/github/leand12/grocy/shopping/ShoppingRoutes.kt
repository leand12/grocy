package io.github.leand12.grocy.shopping

import io.github.leand12.grocy.auth.user
import io.github.leand12.grocy.parseUuid
import io.github.leand12.grocy.uuidParameter
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.serialization.json.JsonObject

/** Para editar usa-se PATCH, só com os campos que mudam: um PUT completo apagaria alterações feitas noutro dispositivo. */
fun Route.shoppingRoutes(shopping: ShoppingService, missing: MissingService) {
    route("/shopping-lists") {
        get { call.respond(shopping.lists()) }
        post { call.respond(HttpStatusCode.Created, shopping.createList(call.user, call.receive<JsonObject>())) }
        // "Atualizar com o que falta": recalcula os itens automáticos.
        post("/refresh") { call.respond(missing.refresh(call.user, call.receive<RefreshInput>())) }
        patch("/{id}") { call.respond(shopping.updateList(call.user, call.uuidParameter("id"), call.receive<JsonObject>())) }
        delete("/{id}") {
            shopping.deleteList(call.user, call.uuidParameter("id"))
            call.respond(HttpStatusCode.NoContent)
        }
    }

    route("/shopping-list-items") {
        get {
            val params = call.request.queryParameters
            call.respond(shopping.items(params["listId"]?.let { parseUuid("listId", it) }, params["includeApplied"] == "true"))
        }
        post { call.respond(HttpStatusCode.Created, shopping.createItem(call.user, call.receive<JsonObject>())) }
        patch("/{id}") { call.respond(shopping.updateItem(call.user, call.uuidParameter("id"), call.receive<JsonObject>())) }
        delete("/{id}") {
            shopping.deleteItem(call.user, call.uuidParameter("id"))
            call.respond(HttpStatusCode.NoContent)
        }
    }
}
