import org.jetbrains.compose.desktop.application.dsl.TargetFormat

val appVersion = project.findProperty("app.version") as String

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
    id("com.android.kotlin.multiplatform.library")
    alias(libs.plugins.kotlinx.serialization)
    id("com.google.osdetector") version "1.7.3"
}

kotlin {
    library(
        module = "eoa",
        android = { androidResources.enable = true },
    )

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.material.icons.extended)

            implementation(libs.adaptive)
            implementation(libs.adaptive.navigation.suite)

            implementation(libs.kermit)
            implementation(libs.okio)
            // implementation(libs.multiprocess.datastore.core)
            implementation(libs.androidx.datastore.core)
            implementation(libs.multiplatform.markdown.renderer.m3)
            implementation(libs.multiplatform.markdown.renderer.coil3)

            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)

            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.client.serialization)
            implementation(libs.ktor.serialization.json)
            implementation(libs.ktor.client.logging)

            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtime)
            implementation(libs.androidx.navigation.compose)
            implementation(libs.androidx.navigationevent.compose)
            implementation(libs.androidx.paging)
            implementation(libs.paging.compose)

            implementation(libs.coil)
            implementation(libs.coil.network.ktor)
            implementation(libs.kotlinx.datetime)
            implementation(libs.room.runtime)
            implementation(libs.room.paging)
            implementation(libs.materialKolor)
            implementation(libs.kolor.picker)

            implementation(libs.orbit.core)
            implementation(libs.orbit.viewmodel)
            implementation(libs.orbit.compose)

            implementation(libs.sonner)
            implementation(libs.compose.placeholder.material3)
            implementation(libs.filekit.dialog)
            implementation(libs.compose.dnd)
            libs.bundles.koog.get().forEach { module ->
                implementation(module.copy()) {
                    // Structured output uses kotlinx.serialization; Jackson requires Android API 26.
                    exclude(group = "ai.koog", module = "serialization-jackson")
                }
            }
            implementation(libs.reveal.core)
            implementation(libs.reveal.shapes)
            implementation(libs.richeditor)

            implementation(libs.cryptography.core)
            implementation(libs.cryptography.provider.base)
            implementation(libs.cryptography.provider.optimal)

            implementation(project.dependencies.project(":composeApp-backend"))
            implementation(project.dependencies.project(":lib:crash-reporter:client"))
            implementation(project.dependencies.project(":lib:sensitive-filter"))
            implementation(project.dependencies.project(":util"))
            //方便切换到闭源后端
            implementation(project.dependencies.project(":eoa-lib:network-html-api"))
            implementation(project.dependencies.project(":eoa-lib:network-graduate-api"))
            implementation(project.dependencies.project(":eoa-lib:network-test-api"))


            implementation(project.dependencies.project(":lib:ktor-platform-engine"))
            implementation(project.dependencies.project(":lib:ics-generator"))
            implementation(project.dependencies.project(":lib:calender-exporter-v2"))
            implementation(project.dependencies.project(":second-class"))
            implementation(project.dependencies.project(":gym"))
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.compose.ui.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.sweet.api.runtime)
        }

        androidMain.dependencies {
            implementation(libs.androidx.work.runtime.ktx)
            implementation(libs.androidx.activityCompose)
            implementation(libs.kotlinx.coroutines.android)
        }

        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.androidx.sqlite.bundled)

            implementation(libs.mkmb.platform.windows)
            implementation(libs.mkmb.platform.linux)
            implementation(libs.mkmb.platform.macos)
//            implementation(libs.multiprocess.datastore.platform.windows)
//            implementation(libs.multiprocess.datastore.platform.linux)
//            implementation(libs.multiprocess.datastore.platform.macos)
        }
    }
}

dependencies {
    androidRuntimeClasspath(libs.compose.ui.tooling)
}

configureAppDependencies(libs.versions.ktor.get())

compose.desktop {
    application {
        mainClass = "MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "SYLU-EOA"
            packageVersion = appVersion

            linux {
                iconFile.set(project.file("desktopAppIcons/LinuxIcon.png"))
            }
            windows {
                iconFile.set(project.file("desktopAppIcons/WindowsIcon.ico"))
            }
            macOS {
                iconFile.set(project.file("desktopAppIcons/MacosIcon.icns"))
                bundleID = "top.kagg886.eoa.desktopApp"
            }
        }

        buildTypes {
            release {
                proguard {
                    isEnabled = false
                }
            }
        }
    }
}


fun getGitCommitCount(): Int {
    return try {
        val process = ProcessBuilder("git", "rev-list", "--count", "HEAD")
            .redirectErrorStream(true)
            .start()

        val output = process.inputStream.bufferedReader().readText().trim()
        output.toIntOrNull() ?: -1
    } catch (e: Exception) {
        println("Error getting git commit count: ${e.message}")
        -1
    }
}

fun getLastCommitSha(): String? {
    return try {
        val process = ProcessBuilder("git", "rev-parse", "HEAD")
            .redirectErrorStream(true)
            .start()

        val output = process.inputStream.bufferedReader().readText().trim()
        if (output.isNotEmpty()) output else null
    } catch (e: Exception) {
        println("Error getting last commit SHA: ${e.message}")
        null
    }
}
