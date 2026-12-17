plugins {
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.multiplatform")
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.kotlinx.atomicfu)
    alias(libs.plugins.buildConfig)
}

group = "top.kagg886.crashreporter.client"
version = "1.0"

buildConfig {
    packageName("top.kagg886.crashreporter.client")
    buildConfigField("APP_VERSION_NAME", providers.gradleProperty("app.version").get())
}

kotlin {
    library(module = "crashreporter.client")

    sourceSets {
        commonMain.dependencies {
            implementation(project.dependencies.project(":lib:ktor-platform-engine"))
            implementation(project.dependencies.project(":util"))
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.io.okio)

            implementation(libs.cryptography.core)
            implementation(libs.cryptography.provider.base)
            implementation(libs.cryptography.provider.optimal)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
