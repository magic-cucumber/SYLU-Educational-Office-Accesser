@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package top.kagg886.eoa

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.tooling.ComposeStackTraceMode
import androidx.compose.ui.window.ComposeUIViewController
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import kotlinx.cinterop.*
import kotlinx.coroutines.flow.MutableSharedFlow
import platform.Foundation.*
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene
import top.kagg886.backend.config.AppSettingsMMKV
import top.kagg886.backend.database.*
import top.kagg886.eoa.util.registerKermitLoggerIfExists
import top.kagg886.eoa.worker.installLightSyncTask
import top.kagg886.eoa.util.longshot.ProvideLongShot
import top.kagg886.report.CrashApp
import top.kagg886.report.CrashConfig
import top.kagg886.util.asTaggedLogger
import top.kagg886.util.initializeMMKV
import kotlin.experimental.ExperimentalNativeApi

private val logger = "MainViewController".asTaggedLogger

@OptIn(ExperimentalForeignApi::class)
private fun handleObjectiveCException(exception: NSException?) {
    if (exception == null) {
        return
    }
    val error = buildString {
        appendLine("NSException: ${exception.name}")
        appendLine("Reason: ${exception.reason.orEmpty()}")
        appendLine("Call stack:")
        append(exception.callStackSymbols.joinToString("\n"))
    }
    logger.a { error }
    CrashConfig.hasUnResolveCrash = true
    CrashConfig.crashText = error
}

class IosApplication {
    private val db: AppDatabase = run {
        initializeMMKV()
        databaseBuilder().build().also { registerKermitLoggerIfExists(it.appLogDao()) }
    }

    private val deepLinks = MutableSharedFlow<String?>(replay = 1, extraBufferCapacity = 16)

    fun startSync(reloadWidget: () -> Unit) = installLightSyncTask(db, reloadWidget)

    fun openUrl(url: String): Boolean = deepLinks.tryEmit(url)

    fun appController(): UIViewController = createController(db, deepLinks)
}

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
private fun createController(db: AppDatabase, flow: MutableSharedFlow<String?>): UIViewController {
    Composer.setDiagnosticStackTraceMode(ComposeStackTraceMode.Auto)
    setUnhandledExceptionHook {
        logger.a(it) { "App crashed" }
        CrashConfig.hasUnResolveCrash = true
        CrashConfig.crashText = it.stackTraceToString()
    }

    NSSetUncaughtExceptionHandler(staticCFunction(::handleObjectiveCException))

    UIApplication.sharedApplication.connectedScenes
        .filterIsInstance<UIWindowScene>()
        .flatMap { it.windows.filterIsInstance<platform.UIKit.UIWindow>() }
        .firstOrNull { it.isKeyWindow() }
        ?.layer
        ?.speed = AppSettingsMMKV.animationSpeed

    val controller = ComposeUIViewController {
        setSingletonImageLoaderFactory { context ->
            ImageLoader.Builder(context)
                .installCoilConfig()
                .build()
        }

        val controller = rememberDeepLinkController()

        var hasUnResolveCrashInfo by remember {
            mutableStateOf(CrashConfig.hasUnResolveCrash)
        }

        if (hasUnResolveCrashInfo) {
            CrashApp(
                error = CrashConfig.crashText,
                onRestart = {
                    CrashConfig.hasUnResolveCrash = false
                    hasUnResolveCrashInfo = false
                }
            )

            return@ComposeUIViewController
        }

        LaunchedEffect(flow) {
            flow.collect { v ->
                controller.handleDeepLink(v)
            }
        }


        CompositionLocalProvider(LocalDatabase provides db) {
            ProvideLongShot {
                App(controller)
            }
        }
    }

    return controller
}
