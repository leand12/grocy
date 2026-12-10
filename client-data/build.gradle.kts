import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Os dados da app, sem ecrãs: a API, a sessão, o que o cliente guarda e a sincronização.
// Compila também para a JVM, para os testes do servidor o porem à prova contra o servidor verdadeiro.
kotlin {
    jvmToolchain(25)
    jvm()
    androidLibrary {
        namespace = "io.github.leand12.grocy.client.data"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
    // Os testes correm no Node.js; quem usa o módulo no browser é o client.
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        nodejs()
    }

    // O Room só existe onde há disco: no Android e na JVM. Na web, os dados ficam em memória.
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("room") {
                withCompilations { it.platformType == KotlinPlatformType.jvm || it.platformType == KotlinPlatformType.androidJvm }
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":shared"))
            api(libs.kotlinx.coroutines.core)
            api(libs.ktor.client.core)
            api(libs.kotlinx.datetime)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }
        named("roomMain").dependencies {
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
        }
        androidMain.dependencies {
            implementation(libs.datastore.preferences)
            implementation(libs.tink.android)
        }
        jvmTest.dependencies {
            implementation(libs.room.testing)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

dependencies {
    add("kspAndroid", libs.room.compiler)
    add("kspJvm", libs.room.compiler)
}

tasks.named<Test>("jvmTest") {
    useJUnitPlatform()
    // O SQLite do Room é uma biblioteca nativa.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    // Os testes das migrações abrem as versões antigas a partir dos esquemas exportados.
    systemProperty("room.schemas", "$projectDir/schemas")
}

// O esquema de cada versão da base fica no git: é a partir dele que se escrevem e testam as migrações.
room3 {
    schemaDirectory("$projectDir/schemas")
}
