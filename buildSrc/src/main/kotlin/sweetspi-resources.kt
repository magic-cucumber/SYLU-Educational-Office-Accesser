import com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.register
import javax.inject.Inject

//FIXME: sweet-spi bug:
fun Project.configureSweetSpi() {
    val stageResources = tasks.register<StageSweetSpiResources>("stageSweetSpiResources") {
        // Resolve the KSP task when Gradle builds the task graph, after it has been registered.
        dependsOn("kspAndroidMain")
        generatedResources.set(layout.buildDirectory.dir("generated/ksp/android/androidMain/resources"))
        packagedResources.set(layout.buildDirectory.dir("generated/sweetspi/android"))
    }

    extensions.configure<KotlinMultiplatformAndroidComponentsExtension> {
        onVariants { variant ->
            checkNotNull(variant.sources.resources)
                .addGeneratedSourceDirectory(stageResources, StageSweetSpiResources::packagedResources)
        }
    }
}

abstract class StageSweetSpiResources @Inject constructor(
    private val fileSystem: FileSystemOperations,
) : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val generatedResources: DirectoryProperty

    @get:OutputDirectory
    abstract val packagedResources: DirectoryProperty

    @TaskAction
    fun stageResources() {
        fileSystem.sync {
            from(generatedResources)
            into(packagedResources)
        }
    }
}
