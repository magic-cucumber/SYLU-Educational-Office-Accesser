import platform.Foundation.NSData
import top.kagg886.eoa.util.longshot.LongShotBridge as Capture
import top.kagg886.eoa.util.longshot.currentLongShotBridge as currentCapture

public class LongShotBridge internal constructor(private val capture: Capture) {
    public fun generatePdf(completion: (NSData?) -> Unit) {
        capture.generatePdf(completion)
    }

    public fun dispose() {
        capture.dispose()
    }
}

public fun currentLongShotBridge(): LongShotBridge? = currentCapture()?.let(::LongShotBridge)
