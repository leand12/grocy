package io.github.leand12.grocy

import io.github.leand12.grocy.auth.AuthService
import io.github.leand12.grocy.auth.LOGIN_RATE_LIMIT
import io.github.leand12.grocy.auth.PasswordHasher
import io.github.leand12.grocy.auth.SetupService
import io.github.leand12.grocy.auth.TOKEN_AUTH
import io.github.leand12.grocy.auth.Tokens
import io.github.leand12.grocy.auth.UserService
import io.github.leand12.grocy.auth.authRoutes
import io.github.leand12.grocy.auth.installAuthentication
import io.github.leand12.grocy.auth.userRoutes
import io.github.leand12.grocy.catalog.unitRoutes
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.auth.authenticate
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jooq.DSLContext
import kotlin.time.Duration.Companion.minutes

fun main() {
    val config = AppConfig.fromEnv()
    val dataSource = Database.connect(config.database)
    Database.migrate(dataSource)

    embeddedServer(Netty, port = config.port) {
        monitor.subscribe(ApplicationStopped) { dataSource.close() }
        module(Database.dsl(dataSource), trustProxyHeaders = config.trustProxyHeaders)
    }.start(wait = true)
}

class Services(db: DSLContext, passwords: PasswordHasher = PasswordHasher(), setupCode: String = Tokens.setupCode()) {
    val users = UserService(db, passwords)
    val auth = AuthService(db, passwords)
    val setup = SetupService(users, setupCode)
}

fun Application.module(db: DSLContext, services: Services = Services(db), trustProxyHeaders: Boolean = false) {
    // Só atrás de um proxy de confiança (o ingress): com isto, o esquema e o IP vêm dos cabeçalhos X-Forwarded-*.
    if (trustProxyHeaders) install(XForwardedHeaders)
    install(ContentNegotiation) { json() }
    installErrorHandling()
    installAuthentication(services.auth)
    install(RateLimit) {
        register(LOGIN_RATE_LIMIT) {
            rateLimiter(limit = 10, refillPeriod = 1.minutes)
            requestKey { call -> call.request.origin.remoteHost }
        }
    }

    launch {
        if (services.setup.required()) {
            log.warn("Ainda não há utilizadores. Código para criar o primeiro: {}", services.setup.code)
        }
    }

    routing {
        get("/health") {
            db.io { it.selectOne().fetch() }
            call.respond(Health(status = "ok"))
        }
        route("/api/v1") {
            authRoutes(services.auth, services.users, services.setup)
            authenticate(TOKEN_AUTH) {
                userRoutes(services.users)
                unitRoutes(db)
            }
        }
    }
}

@Serializable
data class Health(val status: String)
