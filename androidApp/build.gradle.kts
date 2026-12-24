plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Numa release, o CI dá a versão (`-PappVersion=X.Y.Z`, docs/arquitetura.md, Releases); fora dela, a app é
// 0.0.0-dev. O versionCode tem de subir de release para release: X.Y.Z dá X*10000 + Y*100 + Z.
val appVersion = providers.gradleProperty("appVersion").orNull
val appVersionCode = appVersion?.let { version ->
    val match = requireNotNull(Regex("""(\d+)\.(\d+)\.(\d+)""").matchEntire(version)) {
        "A versão tem de ser X.Y.Z, e não $version"
    }
    val (major, minor, patch) = match.destructured.toList().map(String::toInt)
    require(minor < 100 && patch < 100) { "O versionCode só comporta Y e Z até 99, e a versão é $version" }
    major * 10_000 + minor * 100 + patch
} ?: 1

// A keystore das releases só existe no CI, que a tira dos secrets. Sem ela, o APK de release sai sem
// assinatura, e o build local não precisa dela.
val releaseKeystore = providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull

// Com `-PsideBySide`, a versão de debug instala-se ao lado da app da casa, com outro id e outro nome ("Grocy dev"):
// testa-se com o servidor de desenvolvimento (docs/clientes.md, Ambiente) sem tocar na casa nem na outbox da instalada.
val sideBySide = providers.gradleProperty("sideBySide").isPresent

// Só o arranque no Android (Activity, manifesto e ícone); a app está no módulo client.
android {
    namespace = "io.github.leand12.grocy.android"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }
    buildToolsVersion = libs.versions.android.buildTools.get()

    defaultConfig {
        applicationId = "io.github.leand12.grocy"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.compileSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersion ?: "0.0.0-dev"
        manifestPlaceholders["appLabel"] = "@string/app_name"
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        debug {
            if (sideBySide) {
                applicationIdSuffix = ".dev"
                manifestPlaceholders["appLabel"] = "Grocy dev"
            }
        }
        release {
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    implementation(project(":client"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.koin.android)
}
