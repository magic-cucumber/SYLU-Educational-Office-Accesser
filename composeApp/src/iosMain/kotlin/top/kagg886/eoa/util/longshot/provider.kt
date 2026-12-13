@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package top.kagg886.eoa.util.longshot

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import platform.UIKit.screenshotService
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Owns the Compose capture surface and scene screenshot delegate. */
@Composable
fun ProvideLongShot(content: @Composable () -> Unit) {
    val viewController = LocalUIViewController.current
    val layer = rememberGraphicsLayer()
    val root = remember(layer) { LongShotRoot(layer) }
    val registry = remember { LongShotTargetRegistry() }
    val longShotEnabled = remember { mutableStateOf(false) }
    LaunchedEffect(root, registry, viewController) {
        val view = viewController.view
        var service = view.window?.windowScene?.screenshotService
        while (service == null) {
            delay(100.milliseconds)
            service = view.window?.windowScene?.screenshotService
        }
        val delegate = LongShotScreenshotDelegate(this, view, LongShotController(root, registry, view), longShotEnabled)
        service.delegate = delegate
        try {
            awaitCancellation()
        } finally {
            if (service.delegate === delegate) service.delegate = null
        }
    }
    CompositionLocalProvider(
        LocalLongShotTargetRegistry provides registry,
        LocalLongShotEnabled provides longShotEnabled.value,
    ) {
        Box(Modifier.fillMaxSize().onGloballyPositioned {
            root.bounds = it.boundsInRoot()
            root.size = it.size
        }.drawWithContent {
            val request = root.request
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
            root.completed.value = request
        }) { content() }
    }
}

internal class LongShotRoot(val layer: GraphicsLayer) {
    var bounds = Rect.Zero
    var size = IntSize.Zero
    var request by mutableIntStateOf(0)
    val completed = MutableStateFlow(-1)

    suspend fun awaitDraw() = withTimeout(3.seconds) {
        // Let scroll-triggered layout run, then explicitly invalidate our capture layer.
        withFrameNanos { }
        val generation = ++request
        completed.first { it >= generation }
    }

    suspend fun capture() = withTimeout(3.seconds) {
        awaitDraw()
        layer.toImageBitmap()
    }
}
