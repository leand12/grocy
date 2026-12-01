import org.jooq.codegen.gradle.CodegenTask

// O plugin do jOOQ só se declara aqui: traz o JAXB novo, e o AGP, declarado na raiz, precisa do antigo.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.jooq.codegen)
    application
}

kotlin {
    jvmToolchain(25)
    // O plugin do jOOQ só regista o código gerado para Java; aqui a compilação Kotlin passa a depender dele.
    sourceSets.main {
        kotlin.srcDir(tasks.named("jooqCodegen"))
    }
}

application {
    mainClass = "io.github.leand12.grocy.ApplicationKt"
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.rate.limit)
    implementation(libs.ktor.server.forwarded.header)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.jooq)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    implementation(libs.hikari)
    implementation(libs.bouncycastle)
    runtimeOnly(libs.postgresql)
    runtimeOnly(libs.logback)

    jooqCodegen(libs.postgresql)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.content.negotiation)
    testImplementation(libs.postgresql)
    // O cliente de dados, posto à prova contra o servidor verdadeiro (docs/clientes.md, Testes).
    testImplementation(project(":client-data"))
    testRuntimeOnly(libs.junit.launcher)
}

// ─── PostgreSQL local (código jOOQ, testes e run) ───

val postgresPort = 55433
val migrations = layout.projectDirectory.dir("src/main/resources/db/migration")
val postgres = gradle.sharedServices.registerIfAbsent("localPostgres", LocalPostgres::class) {
    parameters.dataDir = layout.buildDirectory.dir("postgres/data")
    parameters.port = postgresPort
}

// O código é gerado a partir do esquema real: as migrações são aplicadas numa base
// temporária antes de cada geração. Sem mudanças nas migrações, a tarefa fica UP-TO-DATE
// e o PostgreSQL nem arranca.
jooq {
    configuration {
        jdbc {
            driver = "org.postgresql.Driver"
            url = "jdbc:postgresql://127.0.0.1:$postgresPort/jooq_codegen"
            user = "postgres"
        }
        generator {
            name = "org.jooq.codegen.KotlinGenerator"
            database {
                name = "org.jooq.meta.postgres.PostgresDatabase"
                inputSchema = "public"
                excludes = "flyway_schema_history"
                isIncludeRoutines = false
            }
            generate {
                isRecords = true
                isPojos = false
                isDaos = false
                isKotlinNotNullRecordAttributes = true
                // Só os caminhos de join "para um" (lote.produto); os "para muitos" geram nomes ambíguos.
                isImplicitJoinPathsToMany = false
                isImplicitJoinPathsManyToMany = false
            }
            target {
                packageName = "io.github.leand12.grocy.db"
            }
        }
    }
}

// As ações doFirst só podem capturar valores locais, não variáveis do script (configuration cache).
tasks.named<CodegenTask>("jooqCodegen") {
    val service = postgres
    val migrationsDir = migrations.asFile
    usesService(service)
    inputs.files(migrations).withPropertyName("migrations").withPathSensitivity(PathSensitivity.RELATIVE)
    doFirst {
        service.get().createDatabase("jooq_codegen", recreate = true)
        service.get().migrate("jooq_codegen", migrationsDir)
    }
}

tasks.test {
    val service = postgres
    useJUnitPlatform()
    // O SQLite do Room, nos testes do cliente, é uma biblioteca nativa.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    usesService(service)
    systemProperty("test.postgres.port", postgresPort)
    doFirst { service.get().ensureStarted() }
}

// `./gradlew :server:run` usa a base "dev", que se mantém entre execuções até um `./gradlew clean`.
// Com `-PdevDatabase=outra`, usa outra base, por exemplo para experimentar uma casa nova sem perder a "dev".
tasks.named<JavaExec>("run") {
    val service = postgres
    val database = providers.gradleProperty("devDatabase").getOrElse("dev")
    usesService(service)
    environment("DATABASE_JDBC_URL", "jdbc:postgresql://127.0.0.1:$postgresPort/$database?user=postgres")
    // Uma pasta por base: a limpeza apaga os ficheiros sem linha na base, por isso duas bases não a podem partilhar.
    environment("IMAGES_DIR", layout.buildDirectory.dir("images/$database").get().asFile.path)
    // A app web do último build de :client:wasmJsBrowserDistribution; sem esse build, http://localhost:8080 fica vazio.
    environment("WEB_DIR", rootProject.layout.projectDirectory.dir("client/build/dist/wasmJs/productionExecutable").asFile.path)
    doFirst { service.get().createDatabase(database) }
}
