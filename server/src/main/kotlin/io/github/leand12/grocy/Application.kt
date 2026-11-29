package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.unitRoutes
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import org.jooq.DSLContext

fun main() {
    val config = AppConfig.fromEnv()
    val dataSource = Database.connect(config.database)
    Database.migrate(dataSource)

    embeddedServer(Netty, port = config.port) {
        monitor.subscribe(ApplicationStopped) { dataSource.close() }
        module(Database.dsl(dataSource))
    }.start(wait = true)
}

fun Application.module(db: DSLContext) {
    install(ContentNegotiation) { json() }

    routing {
        get("/health") {
            db.io { it.selectOne().fetch() }
            call.respond(Health(status = "ok"))
        }
        route("/api/v1") {
            unitRoutes(db)
        }
    }
}

@Serializable
data class Health(val status: String)
