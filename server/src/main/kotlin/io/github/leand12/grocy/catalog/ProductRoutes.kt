package io.github.leand12.grocy.catalog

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

fun Route.productRoutes(products: ProductService) {
    route("/products") {
        get { call.respond(products.list(includeArchived = call.request.queryParameters["includeArchived"] == "true")) }
        post { call.respond(HttpStatusCode.Created, products.create(call.receive<ProductInput>())) }

        route("/{id}") {
            get { call.respond(products.get(call.uuidParameter("id"))) }
            put { call.respond(products.update(call.uuidParameter("id"), call.receive<ProductInput>())) }
            delete {
                products.delete(call.uuidParameter("id"))
                call.respond(HttpStatusCode.NoContent)
            }
            put("/archived") {
                call.respond(products.setArchived(call.uuidParameter("id"), call.receive<ArchivedRequest>().archived))
            }

            route("/barcodes") {
                post { call.respond(HttpStatusCode.Created, products.addBarcode(call.uuidParameter("id"), call.receive<BarcodeInput>())) }
                put("/{barcodeId}") {
                    call.respond(products.updateBarcode(call.uuidParameter("id"), call.uuidParameter("barcodeId"), call.receive<BarcodeInput>()))
                }
                delete("/{barcodeId}") {
                    products.deleteBarcode(call.uuidParameter("id"), call.uuidParameter("barcodeId"))
                    call.respond(HttpStatusCode.NoContent)
                }
            }

            route("/units/{unitId}") {
                put {
                    call.respond(products.putConversion(call.uuidParameter("id"), call.uuidParameter("unitId"), call.receive<ProductUnitInput>()))
                }
                delete {
                    products.deleteConversion(call.uuidParameter("id"), call.uuidParameter("unitId"))
                    call.respond(HttpStatusCode.NoContent)
                }
            }
        }
    }

    get("/barcodes/{code}") { call.respond(products.findBarcode(call.parameters["code"]!!)) }
}
