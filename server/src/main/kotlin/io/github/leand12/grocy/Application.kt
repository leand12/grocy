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
import io.github.leand12.grocy.catalog.CategoryService
import io.github.leand12.grocy.catalog.NamedListService
import io.github.leand12.grocy.catalog.ProductService
import io.github.leand12.grocy.catalog.UnitService
import io.github.leand12.grocy.catalog.categoryRoutes
import io.github.leand12.grocy.catalog.namedListRoutes
import io.github.leand12.grocy.catalog.productRoutes
import io.github.leand12.grocy.catalog.unitRoutes
import io.github.leand12.grocy.db.tables.references.MEAL_SLOT
import io.github.leand12.grocy.db.tables.references.RECIPE_CATEGORY
import io.github.leand12.grocy.db.tables.references.STORE
import io.github.leand12.grocy.images.FileImageStore
import io.github.leand12.grocy.images.ImageService
import io.github.leand12.grocy.images.ImageStore
import io.github.leand12.grocy.images.imageRoutes
import io.github.leand12.grocy.off.HttpOpenFoodFacts
import io.github.leand12.grocy.off.OffService
import io.github.leand12.grocy.off.OpenFoodFacts
import io.github.leand12.grocy.off.offRoutes
import io.github.leand12.grocy.plan.PlanService
import io.github.leand12.grocy.plan.planRoutes
import io.github.leand12.grocy.recipes.RecipeService
import io.github.leand12.grocy.recipes.recipeRoutes
import io.github.leand12.grocy.settings.SettingsService
import io.github.leand12.grocy.settings.settingsRoutes
import io.github.leand12.grocy.shopping.MissingService
import io.github.leand12.grocy.shopping.ShoppingService
import io.github.leand12.grocy.shopping.shoppingRoutes
import io.github.leand12.grocy.stock.StockService
import io.github.leand12.grocy.stock.stockRoutes
import io.github.leand12.grocy.sync.SyncService
import io.github.leand12.grocy.sync.syncRoutes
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
import java.nio.file.Path
import java.time.Clock
import kotlin.time.Duration.Companion.minutes

fun main() {
    val config = AppConfig.fromEnv()
    val dataSource = Database.connect(config.database)
    Database.migrate(dataSource)

    embeddedServer(Netty, port = config.port) {
        monitor.subscribe(ApplicationStopped) { dataSource.close() }
        val db = Database.dsl(dataSource)
        val services = Services(
            db,
            clock = Clock.system(config.timeZone),
            imageStore = FileImageStore(config.imagesDir),
            openFoodFacts = config.openFoodFactsUrl?.let(::HttpOpenFoodFacts),
        )
        module(db, services, config.trustProxyHeaders, config.webDir)
        // Fora de module(): os testes arrancam a aplicação sem a limpeza.
        scheduleCleanup(services.cleanup)
    }.start(wait = true)
}

class Services(
    db: DSLContext,
    passwords: PasswordHasher = PasswordHasher(),
    setupCode: String = Tokens.setupCode(),
    clock: Clock = Clock.system(DEFAULT_TIME_ZONE),
    imageStore: ImageStore,
    openFoodFacts: OpenFoodFacts? = null,
) {
    val users = UserService(db, passwords)
    val auth = AuthService(db, passwords)
    val setup = SetupService(users, setupCode)

    val categories = CategoryService(db)
    val stores = NamedListService(db, STORE, STORE.ID, STORE.NAME, STORE.SORT_ORDER, "store_not_found")
    val mealSlots = NamedListService(db, MEAL_SLOT, MEAL_SLOT.ID, MEAL_SLOT.NAME, MEAL_SLOT.SORT_ORDER, "meal_slot_not_found")
    val recipeCategories =
        NamedListService(db, RECIPE_CATEGORY, RECIPE_CATEGORY.ID, RECIPE_CATEGORY.NAME, RECIPE_CATEGORY.SORT_ORDER, "recipe_category_not_found")
    val units = UnitService(db)
    val products = ProductService(db)
    val stock = StockService(db, clock)
    val recipes = RecipeService(db, clock)
    val plan = PlanService(db)
    val shopping = ShoppingService(db, clock)
    val missing = MissingService(db, clock)
    val sync = SyncService(db, clock)
    val images = ImageService(db, imageStore)
    val off = OffService(openFoodFacts, db, images)
    val settings = SettingsService(db)
    val cleanup = CleanupService(db, clock, imageStore)
}

/** [webDir] é a pasta da app web (o build Wasm do módulo client); sem ela, o servidor só serve a API. */
fun Application.module(db: DSLContext, services: Services, trustProxyHeaders: Boolean = false, webDir: Path? = null) {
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
                categoryRoutes(services.categories)
                namedListRoutes("/stores", services.stores)
                unitRoutes(services.units)
                productRoutes(services.products)
                stockRoutes(services.stock)
                recipeRoutes(services.recipes, services.stock)
                namedListRoutes("/recipe-categories", services.recipeCategories)
                namedListRoutes("/meal-slots", services.mealSlots)
                planRoutes(services.plan)
                imageRoutes(services.images)
                offRoutes(services.off)
                shoppingRoutes(services.shopping, services.missing)
                settingsRoutes(services.settings)
            }
        }
        authenticate(TOKEN_AUTH) {
            syncRoutes(services.sync)
        }
        // Uma rota da API que não existe responde em JSON, e não com a app web.
        route("/api/{...}") { handle { throw notFound("route_not_found", "Esta rota não existe") } }
        route("/sync/{...}") { handle { throw notFound("route_not_found", "Esta rota não existe") } }
        if (webDir != null) webApp(webDir)
    }
}

@Serializable
data class Health(val status: String)
