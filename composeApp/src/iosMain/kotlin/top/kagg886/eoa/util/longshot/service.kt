@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package top.kagg886.eoa.util.longshot

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.withFrameNanos
import kotlinx.cinterop.CValue
import kotlinx.coroutines.*
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.UIKit.*
import platform.darwin.NSObject
import top.kagg886.util.asTaggedLogger
import kotlin.time.Duration.Companion.seconds

internal class LongShotScreenshotDelegate(
    private val scope: CoroutineScope,
    private val view: UIView,
    private val controller: LongShotController,
    private val enabled: MutableState<Boolean>
) : NSObject(), UIScreenshotServiceDelegateProtocol {
    private var capturing = false

    override fun screenshotService(
        screenshotService: UIScreenshotService,
        generatePDFRepresentationWithCompletion: (NSData?, Long, CValue<CGRect>) -> Unit,
    ) {
        val zero = CGRectMake(0.0, 0.0, 0.0, 0.0)

        if (scope.isActive && !capturing && view.window != null) {
            generatePDFRepresentationWithCompletion(null, 0L, zero)
            return
        }

        val snapshot = view.snapshotViewAfterScreenUpdates(false) ?: run {
            generatePDFRepresentationWithCompletion(null, 0L, zero)
            return
        }


        capturing = true
        snapshot.setFrame(view.bounds)
        snapshot.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        snapshot.userInteractionEnabled = true
        snapshot.accessibilityElementsHidden = true
        view.addSubview(snapshot)

        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var data: NSData? = null
            try {
                enabled.value = true
                data = withTimeout(3.seconds) {
                    withFrameNanos { }
                    controller.generate()
                }
            } catch (_: CancellationException) {
                // UIKit still needs a response on timeout or disposal.
            } catch (e: Exception) {
                "LongShot".asTaggedLogger.w(e) { "iOS 整页截图失败" }
            } finally {
                enabled.value = false
                try {
                    withContext(NonCancellable) {
                        withTimeoutOrNull(1.seconds) { controller.awaitRestoredFrame() }
                    }
                } catch (e: Exception) {
                    "LongShot".asTaggedLogger.w(e) { "iOS 截图后画面刷新失败" }
                } finally {
                    snapshot.removeFromSuperview()
                    capturing = false
                    generatePDFRepresentationWithCompletion(data, 0L, zero)
                }
            }
        }
    }
}
