plugins {
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.multiplatform")
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.kotlinx.atomicfu)
    alias(libs.plugins.buildConfig)
}

group = "top.kagg886.sensitive"
version = "1.0"


kotlin {
    library(module = "sensitive")

    sourceSets {
        commonMain.dependencies {
            implementation(project.dependencies.project(":lib:ktor-platform-engine"))
            implementation(project.dependencies.project(":util"))
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
