plugins {
    `kotlin-dsl`
}

dependencies {
    implementation(libs.postgresql)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
}
