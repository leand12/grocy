import org.jooq.codegen.gradle.CodegenTask

// O plugin do jOOQ só se declara aqui: traz o JAXB novo, e o AGP, declarado na raiz, precisa do antigo.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.jooq.codegen)
    alias(libs.plugins.jib)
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
    // A porta lê-se pelo Gradle, para contar na cache da configuração: herdada, ficava a de outra execução.
    providers.environmentVariable("PORT").orNull?.let { environment("PORT", it) }
    doFirst { service.get().createDatabase(database) }
}

// ─── Imagem de contentor (docs/arquitetura.md, Infraestrutura) ───

// O Jib monta a imagem sem Docker: o servidor e, em /app/web, a app web. Numa release, o CI dá a versão
// (`-PappVersion=X.Y.Z`), que é a etiqueta, e o Flux do cluster faz deploy da mais alta (docs/arquitetura.md,
// Releases). Fora dela, a etiqueta é o commit. `./gradlew :server:jibBuildTar` só a monta, em build/jib-image.tar.
val commit = providers.exec { commandLine("git", "rev-parse", "--short", "HEAD") }.standardOutput.asText.map { it.trim() }
val appVersion = providers.gradleProperty("appVersion")
val webDist = rootProject.layout.projectDirectory.dir("client/build/dist/wasmJs/productionExecutable")

jib {
    from {
        image = "eclipse-temurin:25-jre"
    }
    to {
        image = "ghcr.io/leand12/grocy"
        tags = setOf(appVersion.getOrElse(commit.get()))
        // O token do GitHub (com write:packages) vem do ambiente; sem ele, o Jib tenta o login do Docker.
        auth {
            username = providers.environmentVariable("GHCR_USER").orNull
            password = providers.environmentVariable("GHCR_TOKEN").orNull
        }
    }
    container {
        mainClass = "io.github.leand12.grocy.ApplicationKt"
        ports = listOf("8080")
        // Sem root. As imagens ficam num volume montado em /data.
        user = "1000:1000"
        environment = mapOf("WEB_DIR" to "/app/web", "IMAGES_DIR" to "/data/images")
        // A JVM usa até 3/4 do limite de memória do contentor.
        jvmFlags = listOf("-XX:MaxRAMPercentage=75")
        labels = buildMap {
            put("org.opencontainers.image.source", "https://github.com/leand12/grocy")
            put("org.opencontainers.image.licenses", "MIT")
            put("org.opencontainers.image.revision", commit.get())
            appVersion.orNull?.let { put("org.opencontainers.image.version", it) }
        }
    }
    extraDirectories {
        paths {
            path {
                setFrom(webDist.asFile.toPath())
                into = "/app/web"
            }
        }
    }
}

// A imagem leva sempre a app web do mesmo commit. O Jib lê o projeto ao correr, o que a configuration cache não deixa.
listOf("jib", "jibBuildTar", "jibDockerBuild").forEach { name ->
    tasks.named(name) {
        dependsOn(":client:wasmJsBrowserDistribution")
        notCompatibleWithConfigurationCache("O Jib usa Task.project ao correr")
    }
}

// A etiqueta diz que a imagem é aquele commit: com alterações por gravar, mentia.
val uncommitted = providers.exec { commandLine("git", "status", "--porcelain", "--untracked-files=no") }.standardOutput.asText
tasks.named("jib") {
    doFirst {
        check(uncommitted.get().isBlank()) { "Há alterações por gravar: faz commit antes de enviar a imagem." }
    }
}
