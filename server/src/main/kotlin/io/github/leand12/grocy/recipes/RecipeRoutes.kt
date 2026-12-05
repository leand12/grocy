package io.github.leand12.grocy.recipes

import io.github.leand12.grocy.auth.user
import io.github.leand12.grocy.catalog.ArchivedRequest
import io.github.leand12.grocy.stock.CookInput
import io.github.leand12.grocy.stock.StockService
import io.github.leand12.grocy.uuidParameter
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route

fun Route.recipeRoutes(recipes: RecipeService, stock: StockService) {
    route("/recipes") {
        get { call.respond(recipes.list(includeArchived = call.request.queryParameters["includeArchived"] == "true")) }
        post { call.respond(HttpStatusCode.Created, recipes.create(call.receive<RecipeInput>())) }

        route("/{id}") {
            get { call.respond(recipes.get(call.uuidParameter("id"))) }
            put { call.respond(recipes.update(call.uuidParameter("id"), call.receive<RecipeInput>())) }
            delete {
                recipes.delete(call.uuidParameter("id"))
                call.respond(HttpStatusCode.NoContent)
            }
            put("/archived") { call.respond(recipes.setArchived(call.uuidParameter("id"), call.receive<ArchivedRequest>().archived)) }
            get("/availability") {
                call.respond(recipes.availability(call.uuidParameter("id"), call.request.queryParameters["servings"]))
            }
            // 201 com o batch criado; 200 se não havia nada a descontar.
            post("/cook") {
                val result = stock.cook(call.user.userId, call.uuidParameter("id"), call.receive<CookInput>())
                call.respond(if (result.batch != null) HttpStatusCode.Created else HttpStatusCode.OK, result)
            }
        }
    }
}
