package io.github.leand12.grocy.stock

import io.github.leand12.grocy.auth.user
import io.github.leand12.grocy.parseUuid
import io.github.leand12.grocy.uuidParameter
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route

/** As operações criam um batch e respondem 201 com ele, para a app poder oferecer "Desfazer". */
fun Route.stockRoutes(stock: StockService) {
    route("/stock") {
        get { call.respond(stock.summary()) }

        route("/lots") {
            get {
                val params = call.request.queryParameters
                val lots = stock.lots(
                    productId = params["productId"]?.let { parseUuid("productId", it) },
                    locationId = params["locationId"]?.let { parseUuid("locationId", it) },
                    includeEmpty = params["includeEmpty"] == "true",
                )
                call.respond(lots)
            }
            put("/{id}") { call.respond(stock.editLot(call.uuidParameter("id"), call.receive<LotInput>())) }
        }

        post("/purchase") { call.respond(HttpStatusCode.Created, stock.purchase(call.user.userId, call.receive<PurchaseInput>())) }
        post("/consume") { call.respond(HttpStatusCode.Created, stock.consume(call.user.userId, call.receive<ConsumeInput>())) }
        post("/open") { call.respond(HttpStatusCode.Created, stock.open(call.user.userId, call.receive<OpenInput>())) }
        post("/freeze") { call.respond(HttpStatusCode.Created, stock.freeze(call.user.userId, call.receive<FreezeInput>())) }
        post("/thaw") { call.respond(HttpStatusCode.Created, stock.thaw(call.user.userId, call.receive<FreezeInput>())) }
        post("/transfer") { call.respond(HttpStatusCode.Created, stock.transfer(call.user.userId, call.receive<TransferInput>())) }
        post("/adjust") { call.respond(HttpStatusCode.Created, stock.adjust(call.user.userId, call.receive<AdjustInput>())) }

        route("/batches") {
            get {
                val params = call.request.queryParameters
                val limit = params["limit"]?.toIntOrNull()?.coerceIn(1, 200) ?: 50
                call.respond(stock.batches(params["productId"]?.let { parseUuid("productId", it) }, limit))
            }
            post("/{id}/undo") { call.respond(stock.undo(call.uuidParameter("id"))) }
        }
    }

    post("/shopping-lists/apply") {
        call.respond(HttpStatusCode.Created, stock.applyShoppingList(call.user.userId, call.receive<ApplyInput>()))
    }
}
