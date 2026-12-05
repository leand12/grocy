plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

// Código partilhado entre o servidor e os clientes. Por agora só JVM; Android, Wasm e iOS
// entram quando houver app. Em commonMain não há java.*: só Kotlin puro.
kotlin {
    jvmToolchain(25)
    jvm()

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

tasks.named<Test>("jvmTest") {
    useJUnitPlatform()
}
