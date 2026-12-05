package io.github.leand12.grocy.plan

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.parseDate
import io.github.leand12.grocy.uuidParameter
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route

/** As refeições do dia (/meal-slots) usam as rotas das listas simples, em Application.kt. */
fun Route.planRoutes(plan: PlanService) {
    route("/meal-rotations") {
        get { call.respond(plan.rotations()) }
        post { call.respond(HttpStatusCode.Created, plan.createRotation(call.receive<RotationInput>())) }
        route("/{id}") {
            get { call.respond(plan.rotation(call.uuidParameter("id"))) }
            put { call.respond(plan.updateRotation(call.uuidParameter("id"), call.receive<RotationInput>())) }
            delete {
                plan.deleteRotation(call.uuidParameter("id"))
                call.respond(HttpStatusCode.NoContent)
            }
            put("/cells/{week}/{weekday}/{slotId}") {
                val cell = plan.putCell(
                    rotationId = call.uuidParameter("id"),
                    week = call.intParameter("week"),
                    weekday = call.intParameter("weekday"),
                    slotId = call.uuidParameter("slotId"),
                    input = call.receive<EntriesInput>(),
                )
                call.respond(cell)
            }
        }
    }

    route("/meal-plan") {
        get {
            val params = call.request.queryParameters
            val from = parseDate("from", params["from"] ?: missing("from"))
            val to = parseDate("to", params["to"] ?: missing("to"))
            call.respond(plan.plan(from, to))
        }
        route("/{date}/{slotId}") {
            put {
                val date = parseDate("date", call.parameters["date"]!!)
                call.respond(plan.putOverride(date, call.uuidParameter("slotId"), call.receive<EntriesInput>()))
            }
            delete {
                plan.deleteOverride(parseDate("date", call.parameters["date"]!!), call.uuidParameter("slotId"))
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}

private fun ApplicationCall.intParameter(name: String): Int =
    parameters[name]?.toIntOrNull() ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_value", "'$name' tem de ser um número inteiro")

private fun missing(name: String): Nothing = throw ApiException(HttpStatusCode.BadRequest, "invalid_date", "Falta '$name' (AAAA-MM-DD)")
