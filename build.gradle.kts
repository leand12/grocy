import org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenEnvSpec
import org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenPlugin
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsEnvSpec
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsPlugin
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsRootPlugin

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}

// O Kotlin/Wasm usa o Node.js e o wasm-opt do flake: os que o plugin descarregaria não correm no NixOS.
allprojects {
    plugins.withType<WasmNodeJsRootPlugin> { the<WasmNodeJsEnvSpec>().download = false }
    plugins.withType<WasmNodeJsPlugin> { the<WasmNodeJsEnvSpec>().download = false }
    plugins.withType<BinaryenPlugin> { the<BinaryenEnvSpec>().download = false }
}
